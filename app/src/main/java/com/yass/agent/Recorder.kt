package com.yass.agent

data class Step(
    val index: Int,
    val type: String,
    val packageName: String,
    val label: String,
    val viewId: String,
    val className: String,
    val bounds: String,
    val time: Long
)

object Recorder {

    @Volatile
    var isRecording: Boolean = false
        private set

    private const val MAX_STEPS = 500
    private val lock = Any()
    private val list = ArrayList<Step>()
    private var lastScreenKey = ""

    fun start() {
        synchronized(lock) {
            list.clear()
            lastScreenKey = ""
        }
        isRecording = true
    }

    fun stop() {
        isRecording = false
    }

    fun clear() {
        synchronized(lock) {
            list.clear()
            lastScreenKey = ""
        }
    }

    fun steps(): List<Step> = synchronized(lock) { ArrayList(list) }

    fun add(
        type: String,
        packageName: String,
        label: String,
        viewId: String,
        className: String,
        bounds: String
    ) {
        if (!isRecording) return
        synchronized(lock) {
            if (list.size >= MAX_STEPS) return
            list.add(
                Step(
                    index = list.size + 1,
                    type = type,
                    packageName = packageName,
                    label = label,
                    viewId = viewId,
                    className = className,
                    bounds = bounds,
                    time = System.currentTimeMillis()
                )
            )
        }
    }

    fun addScreenChange(packageName: String, className: String) {
        if (!isRecording) return
        val key = "$packageName/$className"
        synchronized(lock) {
            if (key == lastScreenKey) return
            lastScreenKey = key
        }
        add("ECRAN", packageName, className, "", className, "")
    }
}
