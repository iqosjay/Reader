package lib.roy.ktv.navigation

import androidx.annotation.MainThread
import lib.roy.ktv.widget.ActivityLayout

/** 每个页面实例只持有自己的导航凭据，迟到的回调不能关闭新页面。 */
@MainThread
class VirtualNavigator internal constructor(
  private val layout: ActivityLayout,
  private val source: Long
) {
  /** 参数随栈项跨配置变化保留，只传业务数据，避免持有旧窗口或 View。 */
  fun push(type: ActivityClass, sharedKey: String? = null, input: Any? = null, animated: Boolean = true): Boolean {
    return layout.navigate(source, animated) {
      push(source, type, sharedKey, input = input)
    }
  }

  fun replace(type: ActivityClass, input: Any? = null, animated: Boolean = true): Boolean {
    return layout.navigate(source, animated) {
      push(source, type, null, replace = true, input = input)
    }
  }

  fun pop(result: Any? = null, animated: Boolean = true): Boolean {
    return layout.navigate(source, animated) {
      pop(source, result = result)
    }
  }

  fun popTo(type: ActivityClass, result: Any? = null): Boolean {
    return layout.navigate(source) {
      pop(source, type, result)
    }
  }
}
