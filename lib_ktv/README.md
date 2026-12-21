# lib_ktv

KTV（Kotlin Traditional View）通过一个 `ActivityLayout` 管理多个虚拟页面。Reader 使用仓库内的独立副本，最低支持 Android 7.0（API 24）。

## 页面

`VirtualActivity` 没有泛型。实现 `onCreateView(inflater, parent)` 并返回尚未挂载的 View，就能创建一个普通页面。容器负责挂载视图、分发生命周期事件和处理返回。页面可以在 `onInitialize()` 中初始化视图。

Reader 的 [`BaseActivity<VM, Binding>`](../app/src/main/java/com/roy/android/reader/base/BaseActivity.kt) 在应用层接入 MVVM 和 DataBinding。业务页面声明 `layoutId` 和 `modelClass`，在 `onPageCreated()` 中使用 `binding` 和 `viewModel`，在 `onPageDestroyed()` 中释放页面资源。新页面还需要在 [LauncherActivity](../app/src/main/java/com/roy/android/reader/modules/main/LauncherActivity.kt) 的 `pages` 中登记构造方法。

## 导航与重建

- 宿主使用 `ViewModelProvider` 获取 `VirtualActivityStack`，先恢复已登记的页面，再调用 `ActivityLayout.bind()`。系统返回交给 `ActivityLayout.onBackPressed()`，返回 `false` 时由宿主处理。
- 页面通过 `navigator.push()`、`replace()` 和 `pop()` 操作页面栈。目标页在恢复到 `RESUMED` 后通过 `onPageResult()` 接收一次结果。需要跨进程重建的参数与结果使用小型 Bundle。
- 每个栈项独立持有 ViewModelStore。配置变化时重新创建页面对象和视图，出栈后清理对应的 Store。涉及视图的协程和观察者应绑定 `viewLifecycleOwner`。
- 两页转场期间最多处于 `STARTED`，转场完成后只有栈顶页面可以进入 `RESUMED`。被覆盖的页面停在 `CREATED`。
- 设置相同的 `transitionName` 并传入 `sharedKey` 可共享文字、图片或组合封面。目标内容异步加载时可调用 `postponeEnterTransition()`，加载完成后调用 `startPostponedEnterTransition()`。超时或匹配失败时回退到普通转场。
