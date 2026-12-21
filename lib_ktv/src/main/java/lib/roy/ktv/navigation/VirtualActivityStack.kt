package lib.roy.ktv.navigation

import android.os.Bundle
import android.os.Parcelable
import android.util.SparseArray
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import lib.roy.ktv.base.VirtualActivity

typealias ActivityClass = Class<out VirtualActivity>

/** 由容器的 ViewModelProvider 持有。跨配置变化只保存页面描述、状态和 VM，不保存页面或工厂。 */
class VirtualActivityStack : ViewModel() {
  internal class Entry(val id: Long, val type: ActivityClass, val sharedKey: String?, val input: Any? = null) {
    val store = ViewModelStore()
    var result: Any? = null
    var pageState: Bundle? = null
    var hierarchy: SparseArray<Parcelable>? = null

    fun clear() {
      store.clear()
      hierarchy = null
      pageState = null
      result = null
    }
  }

  internal class Change(
    val from: Entry,
    val to: Entry,
    val forward: Boolean,
    val removed: List<Entry> = emptyList()
  ) {
    val sharedKey get() = if (forward) to.sharedKey else from.sharedKey
  }

  private var nextId = 0L
  private val entries = mutableListOf<Entry>()
  internal val activities: List<Entry> get() = entries
  internal val top get() = entries.last()
  internal var change: Change? = null
    private set

  internal fun initialize(root: ActivityClass) {
    if (entries.isEmpty()) {
      entries.add(Entry(++nextId, root, null))
    }
  }

  // Keep view hierarchies in memory. Only small arguments and explicit page state cross process boundaries.
  internal fun saveState(): Bundle = Bundle().apply {
    putLong("lastId", nextId)
    entries.forEachIndexed { index, entry ->
      putBundle(index.toString(), Bundle().apply {
        putLong("id", entry.id)
        putString("type", entry.type.name)
        putString("sharedKey", entry.sharedKey)
        putBundle("input", entry.input as? Bundle)
        putBundle("result", entry.result as? Bundle)
        putBundle("state", entry.pageState)
      })
    }
  }

  fun restoreState(saved: Bundle?, root: ActivityClass, types: Collection<ActivityClass>) {
    if (null == saved || entries.isNotEmpty()) {
      return
    }
    nextId = saved.getLong("lastId")
    while (true) {
      val data = saved.getBundle(entries.size.toString()) ?: break
      val type = types.firstOrNull { it.name == data.getString("type") } ?: break
      if (entries.isEmpty() && type != root) {
        break
      }
      val entry = Entry(data.getLong("id"), type, data.getString("sharedKey"), data.getBundle("input"))
      entry.pageState = data.getBundle("state")
      entry.result = data.getBundle("result")
      entries.add(entry)
    }
  }

  internal fun canNavigate(source: Long): Boolean {
    return null == change && source == entries.lastOrNull()?.id
  }

  internal fun push(source: Long, type: ActivityClass, sharedKey: String?, replace: Boolean = false, input: Any? = null): Change? {
    if (!canNavigate(source)) {
      return null
    }
    val from = top
    val to = Entry(++nextId, type, sharedKey, input)
    val removed = if (replace) listOf(entries.removeAt(entries.lastIndex)) else emptyList()
    entries.add(to)
    return Change(from, to, true, removed).also { change = it }
  }

  internal fun pop(source: Long, target: ActivityClass? = null, result: Any? = null): Change? {
    if (!canNavigate(source)) {
      return null
    }
    val index = if (null == target) entries.lastIndex - 1 else entries.indexOfLast { it.type == target }
    if (index !in 0 until entries.lastIndex) {
      return null
    }
    val from = top
    val removed = entries.subList(index + 1, entries.size).toList().asReversed()
    entries.subList(index + 1, entries.size).clear()
    top.result = result
    return Change(from, top, false, removed).also { change = it }
  }

  internal fun complete(transition: Change) {
    if (change === transition) {
      transition.removed.forEach { it.clear() }
      change = null
    }
  }

  override fun onCleared() {
    change?.let(::complete)
    entries.asReversed().forEach { it.clear() }
    entries.clear()
  }
}

// 被覆盖的虚拟页不能继续收集 STARTED 的 UI 数据；转场期间两端只绘制，不接收导航事件。
internal fun activityState(host: Lifecycle.State, top: Boolean, transitioning: Boolean): Lifecycle.State {
  val limit = when {
    transitioning -> Lifecycle.State.STARTED
    top           -> Lifecycle.State.RESUMED
    else          -> Lifecycle.State.CREATED
  }
  return minOf(host, limit)
}
