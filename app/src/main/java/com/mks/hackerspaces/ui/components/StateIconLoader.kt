package com.mks.hackerspaces.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import com.mks.hackerspaces.ui.map.LogoQueue
import com.mks.hackerspaces.ui.map.LogoStore
import com.mks.hackerspaces.ui.map.Plate
import com.mks.hackerspaces.ui.map.plateFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The biggest size a state icon is shown at: the detail screen. */
private const val ICON_DP = 56

class StateIcon(val bitmap: Bitmap, val plate: Plate)

/**
 * The state icons of what is on screen, for lists and map alike. Each part of the screen says
 * which ones it shows with [want] and takes it back with [release]; only those are downloaded, a
 * few at a time. Loaded ones stay in memory (there are few and small). Main thread only.
 */
class StateIconLoader private constructor(context: Context) {
    private val store = LogoStore(context, (ICON_DP * context.resources.displayMetrics.density).toInt(), "state_icons")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queue = LogoQueue()
    private val wanted = LinkedHashMap<Any, List<String>>()
    private val icons = mutableStateMapOf<String, StateIcon>()
    /** Grows with every download that ends, well or not. */
    var version by mutableIntStateOf(0)
        private set
    /** The setting that accepts invalid certificates. */
    var unsafe = false

    operator fun get(url: String): StateIcon? = icons[url]

    fun hasFailed(url: String) = queue.hasFailed(url)

    fun want(owner: Any, urls: List<String>) {
        wanted[owner] = urls
        show()
    }

    fun release(owner: Any) {
        if (wanted.remove(owner) != null) show()
    }

    /** Whatever failed gets another chance, for instance when the network is back. */
    fun retry() = start(queue.retry())

    private fun show() = start(queue.show(wanted.values.flatten()))

    private fun start(urls: List<String>) {
        urls.forEach { url ->
            scope.launch {
                val icon = store.load(url, unsafe)?.let { bitmap ->
                    withContext(Dispatchers.Default) { plateOf(bitmap)?.let { StateIcon(bitmap, it) } }
                }
                if (icon != null) icons[url] = icon
                val next = queue.finished(url, icon != null)
                version++
                start(next)
            }
        }
    }

    /** Null for a picture with nothing to see. */
    private fun plateOf(bitmap: Bitmap): Plate? {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return plateFor(pixels)
    }

    companion object {
        private var instance: StateIconLoader? = null

        fun get(context: Context): StateIconLoader =
            instance ?: StateIconLoader(context.applicationContext).also { instance = it }
    }
}
