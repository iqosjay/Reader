package lib.roy.ktv.widget

import android.content.Context
import android.os.Bundle
import android.util.AttributeSet
import android.util.SparseArray
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import lib.roy.ktv.animation.TransitionController
import lib.roy.ktv.base.VirtualActivity
import lib.roy.ktv.navigation.ActivityRoutes
import lib.roy.ktv.navigation.VirtualActivityStack
import lib.roy.ktv.navigation.VirtualActivityStack.Change
import lib.roy.ktv.navigation.VirtualActivityStack.Entry
import lib.roy.ktv.navigation.activityState

/** 唯一挂载页面 View 的容器。宿主重建时使用新 Context 和原栈项中的数据。 */
class ActivityLayout(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) :
  FrameLayout(context, attrs, defStyleAttr, defStyleRes), LifecycleEventObserver {
  constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : this(context, attrs, defStyleAttr, 0)
  constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, 0)
  constructor(context: Context) : this(context, null)

  private val transitions = TransitionController(this)
  private val activities = linkedMapOf<Entry, VirtualActivity>()
  private lateinit var stack: VirtualActivityStack
  private lateinit var routes: ActivityRoutes
  private var owner: LifecycleOwner? = null

  val currentActivity: VirtualActivity?
    get() = if (null != owner && null == stack.change) activities[stack.top] else null

  fun saveState(): Bundle {
    stack.activities.forEach { activities[it]?.saveState() }
    return stack.saveState()
  }

  fun bind(
    owner: LifecycleOwner,
    stack: VirtualActivityStack,
    root: VirtualActivity,
    routes: ActivityRoutes,
    saved: Bundle?
  ) {
    check(null == this.owner && Lifecycle.State.DESTROYED != owner.lifecycle.currentState)
    this.stack = stack
    this.routes = routes
    this.owner = owner
    val rootKey = routes.key(root)
    stack.restoreState(saved, rootKey, routes)
    stack.initialize(rootKey)
    stack.activities.forEach { entry ->
      val page = if (entry === stack.activities.first()) root else routes.restore(entry.type, entry.input ?: Bundle.EMPTY)
      attach(entry, page).visibility = if (entry === stack.top) View.VISIBLE else View.INVISIBLE
    }
    owner.lifecycle.addObserver(this)
  }

  private fun attach(entry: Entry, activity: VirtualActivity): View {
    activities[entry] = activity
    activity.attach(this, entry)
    addView(activity.root)
    activity.root.requestApplyInsets()
    return activity.root
  }

  private fun detach(entry: Entry) {
    val activity = activities.remove(entry) ?: return
    removeView(activity.root)
    activity.destroy()
  }

  private fun synchronize() {
    val host = owner?.lifecycle?.currentState ?: return
    if (host < Lifecycle.State.CREATED) {
      return
    }
    val change = stack.change
    activities.toList().forEach { (entry, activity) ->
      val animating = entry === change?.from || entry === change?.to
      activity.moveTo(activityState(host, stack.top === entry, animating))
    }
  }

  internal fun presentActivity(source: Long, page: VirtualActivity, sharedKey: String?, animated: Boolean, replace: Boolean): Boolean {
    if (!page.isNew) {
      return false
    }
    return navigate(source, animated, page) {
      presentActivity(source, routes.key(page), sharedKey, replace, Bundle(page.args))
    }
  }

  internal fun navigate(
    source: Long,
    animated: Boolean,
    page: VirtualActivity? = null,
    operation: VirtualActivityStack.() -> Change?
  ): Boolean {
    if (Lifecycle.State.RESUMED != owner?.lifecycle?.currentState || !stack.canNavigate(source)) {
      return false
    }
    if (activities.getValue(stack.top).dispatchingLifecycle) {
      return false
    }
    val change = stack.operation() ?: return false
    show(change, animated, page)
    return true
  }

  /** An external intent can arrive before the host resumes or while a page is still entering. */
  fun popToRoot(animated: Boolean = true): Boolean {
    if (null == owner) {
      return false
    }
    if (!animated) {
      transitions.finish()
    }
    val change = stack.pop(stack.top.id, toRoot = true) ?: return false
    show(change, animated)
    return true
  }

  private fun show(change: Change, animated: Boolean, page: VirtualActivity? = null) {
    val outgoing = activities.getValue(change.from).root
    val incoming = activities[change.to]?.root ?: attach(change.to, checkNotNull(page))
    incoming.visibility = View.VISIBLE
    outgoing.clearFocus()
    synchronize()
    fun complete() {
      outgoing.visibility = View.INVISIBLE
      change.removed.forEach(::detach)
      stack.complete(change)
      synchronize()
    }
    if (animated && Lifecycle.State.RESUMED == owner?.lifecycle?.currentState) {
      // 替换浮入的页面时，让旧页向下退出，避免被新页面盖住。
      val exitDown = change.from in change.removed && activities.getValue(change.from).slidesVertically
      val forward = change.forward && !exitDown
      val vertical = exitDown || forward && activities.getValue(change.to).slidesVertically
      if (exitDown && change.forward) {
        outgoing.bringToFront()
      }
      transitions.play(outgoing, activities.getValue(change.to), forward, change.sharedKey, vertical, ::complete)
    } else {
      complete()
    }
  }

  fun onBackPressed(): Boolean {
    if (null != stack.change || Lifecycle.State.RESUMED != owner?.lifecycle?.currentState) {
      return true
    }
    return activities.getValue(stack.top).onBackPressed()
  }

  override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
    return (null != owner && null != stack.change) || super.dispatchTouchEvent(ev)
  }

  override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
    when (event) {
      Lifecycle.Event.ON_DESTROY -> {
        owner = null
        source.lifecycle.removeObserver(this)
        transitions.finish()
        activities.keys.toList().asReversed().forEach { entry ->
          activities.getValue(entry).saveState()
          entry.hierarchy = SparseArray()
          activities.getValue(entry).root.saveHierarchyState(entry.hierarchy)
          detach(entry)
        }
      }
      Lifecycle.Event.ON_PAUSE   -> {
        transitions.finish()
        synchronize()
      }
      else                       -> synchronize()
    }
  }
}
