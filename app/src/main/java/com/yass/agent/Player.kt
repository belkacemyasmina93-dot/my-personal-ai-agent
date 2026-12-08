package com.yass.agent

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo

object Player {

    @Volatile
    var isPlaying: Boolean = false
        private set

    @Volatile
    var status: String = "Prêt"
        private set

    @Volatile
    private var stopRequested = false

    private val lock = Any()
    private val logList = ArrayList<String>()

    private val sensitiveWords = listOf(
        "payer", "paiement", "acheter", "commander", "supprimer", "virement",
        "pay", "buy", "purchase", "delete", "checkout"
    )

    fun log(): List<String> = synchronized(lock) { ArrayList(logList) }

    private fun addLog(line: String) {
        synchronized(lock) { logList.add(line) }
    }

    fun stop() {
        stopRequested = true
    }

    // Retourne null si le rejeu a démarré, sinon le message d'erreur.
    fun start(steps: List<Step>): String? {
        if (isPlaying) return "Un rejeu est déjà en cours."
        val service = AgentAccessibilityService.instance
            ?: return "Le service d'accessibilité n'est pas actif."
        val clicks = steps.filter { it.type == "CLIC" }
        if (clicks.isEmpty()) return "Aucun clic enregistré."

        synchronized(lock) { logList.clear() }
        stopRequested = false
        isPlaying = true
        status = "Rejeu en cours…"
        service.showStopOverlay()
        Thread { runSteps(service, clicks) }.start()
        return null
    }

    private fun runSteps(service: AgentAccessibilityService, clicks: List<Step>) {
        try {
            Thread.sleep(600)
            for ((i, step) in clicks.withIndex()) {
                if (stopRequested) {
                    finish("Arrêté par toi")
                    return
                }
                val name = displayName(step)
                status = "Étape ${i + 1}/${clicks.size} : $name"
                val error = playStep(service, step)
                if (stopRequested) {
                    finish("Arrêté par toi")
                    return
                }
                if (error != null) {
                    addLog("✗ ${i + 1}. $name — $error")
                    finish("Arrêté : $error")
                    return
                }
                addLog("✓ ${i + 1}. $name")
                Thread.sleep(800)
            }
            finish("Terminé : ${clicks.size} étapes réussies")
        } catch (e: Exception) {
            finish("Erreur : ${e.message}")
        }
    }

    private fun finish(message: String) {
        status = message
        isPlaying = false
        AgentAccessibilityService.instance?.hideStopOverlay()
    }

    private fun displayName(step: Step): String =
        step.label.ifBlank { step.viewId.substringAfterLast('/') }.ifBlank { step.className }

    private fun isSensitive(label: String): Boolean {
        val lower = label.lowercase()
        return sensitiveWords.any { lower.contains(it) }
    }

    // Retourne null si l'étape a réussi (et a été vérifiée), sinon un message d'erreur.
    private fun playStep(service: AgentAccessibilityService, step: Step): String? {
        if (isSensitive(step.label)) {
            return "action sensible (« ${step.label} ») : validation humaine requise"
        }

        val before = signature(service)

        if (step.packageName == "com.android.systemui") {
            val l = step.label.lowercase()
            val ok = when {
                l.contains("accueil") ->
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                l.contains("récentes") || l.contains("recentes") ->
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
                l.contains("retour") ->
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                else -> return "bouton système inconnu"
            }
            if (!ok) return "action système refusée"
        } else {
            if (!waitForPackage(service, step.packageName, 6000)) {
                return "l'application ${step.packageName.substringAfterLast('.')} n'est pas à l'écran"
            }
            val error = clickInApp(service, step)
            if (error != null) return error
        }

        return if (waitForChange(service, before, 4000)) null
        else "résultat non vérifié (l'écran n'a pas changé)"
    }

    private fun clickInApp(service: AgentAccessibilityService, step: Step): String? {
        val root = service.rootInActiveWindow ?: return "écran illisible"
        var target: AccessibilityNodeInfo? = null

        if (step.viewId.isNotBlank()) {
            val nodes = root.findAccessibilityNodeInfosByViewId(step.viewId) ?: emptyList()
            target = pick(nodes, step.label)
        }
        if (target == null && step.label.isNotBlank()) {
            val nodes = root.findAccessibilityNodeInfosByText(step.label) ?: emptyList()
            target = pick(nodes, step.label)
        }

        if (target != null) {
            val clickable = clickableAncestor(target)
                ?: return "élément « ${displayName(step)} » non cliquable"
            return if (clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) null
            else "le clic a été refusé"
        }

        // Dernier recours : coordonnées, seulement pour un élément sans nom ni identifiant.
        if (step.label.isBlank() && step.viewId.isBlank()) {
            val point = parseBounds(step.bounds) ?: return "élément introuvable"
            addLog("… position de secours pour une étape sans nom")
            return if (service.tap(point.first, point.second)) null else "geste refusé"
        }
        return "élément introuvable : ${displayName(step)}"
    }

    private fun pick(nodes: List<AccessibilityNodeInfo>, label: String): AccessibilityNodeInfo? {
        val visible = nodes.filter { it.isVisibleToUser && !it.isPassword }
        if (visible.isEmpty()) return null
        if (visible.size == 1) return visible[0]
        if (label.isBlank()) return null
        visible.firstOrNull { labelOf(it).equals(label, ignoreCase = true) }?.let { return it }
        visible.firstOrNull { labelOf(it).contains(label, ignoreCase = true) }?.let { return it }
        return null
    }

    private fun labelOf(node: AccessibilityNodeInfo): String =
        node.text?.toString().orEmpty().ifBlank { node.contentDescription?.toString().orEmpty() }

    private fun clickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 8) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    private fun parseBounds(bounds: String): Pair<Float, Float>? {
        val match = Regex("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]").find(bounds) ?: return null
        val (left, top, right, bottom) = match.destructured
        return Pair(
            (left.toFloat() + right.toFloat()) / 2f,
            (top.toFloat() + bottom.toFloat()) / 2f
        )
    }

    private fun signature(service: AgentAccessibilityService): String {
        val root = service.rootInActiveWindow ?: return "none"
        val snap = ScreenReader.read(root)
        return snap.packageName + "|" +
            snap.elements.take(40).joinToString(";") { it.text + it.description + it.viewId }
    }

    private fun waitForPackage(
        service: AgentAccessibilityService,
        packageName: String,
        timeoutMs: Long
    ): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (stopRequested) return false
            if (service.rootInActiveWindow?.packageName?.toString() == packageName) return true
            Thread.sleep(300)
        }
        return false
    }

    private fun waitForChange(
        service: AgentAccessibilityService,
        before: String,
        timeoutMs: Long
    ): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (stopRequested) return false
            Thread.sleep(300)
            if (signature(service) != before) return true
        }
        return false
    }
}
