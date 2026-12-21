# lib_ktv

KTV（Kotlin Traditional View）通过一个 `ActivityLayout` 管理多个虚拟页面。Reader 使用仓库内的独立副本，最低支持 Android 7.0（API 24）。

## 页面

`VirtualActivity` 管理页面生命周期。容器在调用 `onCreate()` 前提供宿主 Context，此时可以创建 Kotlin 视图并调用一次 `setContentView()`。页面挂载后，容器先调用 `onInitialize()`，再恢复该页面的控件状态。

Reader 的 [BaseActivity](../app/src/main/java/com/roy/android/reader/base/BaseActivity.kt) 使用 `BaseActivity<IV, P>` 接入 MVP。业务页实现继承 `IBaseView` 的视图接口，通过 `createPresenter()` 提供对应的 Presenter。需要控件的初始化放在 `onViewCreated()`，清理放在 `onViewDestroyed()`。

## 导航与重建

- 调用 `presentActivity(SettingsActivity())` 直接打开页面，调用 `replaceActivity(ReadingActivity(bookId))` 替换当前页。用 `finish(result)` 返回，上一页恢复到 `RESUMED` 后通过 `onPageResult()` 接收一次结果。
- 每个栈项独立持有 Presenter。页面进入 `STARTED` 时连接视图，停止时清空 `iv`，并取消 `observe` 启动的订阅。栈项出栈且转场结束时，容器关闭 Presenter，取消其余工作。在页面内访问控件的协程使用 `viewLifecycleOwner`。
- 旋转屏幕或切换主题时，新宿主通过会话标识接管页面栈，重新创建页面和视图。进程重建时，系统 Bundle 只保存稳定的页面标识、参数、结果和显式保存的小型状态。新增页面需在 [ReaderRoutes](../app/src/main/java/com/roy/android/reader/modules/main/ReaderRoutes.kt) 中登记标识、参数检查和恢复方式。
- 系统返回交给 `ActivityLayout.onBackPressed()`，返回 `false` 时由宿主处理。
- 两页转场期间最多处于 `STARTED`，转场完成后只有栈顶页面可以进入 `RESUMED`。被覆盖的页面停在 `CREATED`。
- 在 `bind()` 前设置 `ActivityLayout.transitionListener` 可让共享控件跟随页面转场。动画开始前收到 `onPrepare()`，随后每帧通过 `onProgress()` 获得插值后的进度。初次挂载、直接切换和动画结束都会在目标页恢复前调用 `onSettled()`。宿主销毁时在 `onDetached()` 释放控件引用。
- 设置相同的 `transitionName` 并传入 `sharedKey` 可共享文字、图片或组合封面。目标内容异步加载时可调用 `postponeEnterTransition()`，加载完成后调用 `startPostponedEnterTransition()`。超时或匹配失败时回退到普通转场。
