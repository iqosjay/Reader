package lib.roy.ktv.navigation

import androidx.lifecycle.Lifecycle.State
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import lib.roy.ktv.base.VirtualActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualActivityStackTest {
  private abstract class ListActivity : VirtualActivity()
  private abstract class DetailActivity : VirtualActivity()

  class TrackedModel : ViewModel() {
    var cleared = 0

    override fun onCleared() {
      ++cleared
    }
  }

  private fun provider(store: ViewModelStore): ViewModelProvider {
    val owner = object : ViewModelStoreOwner {
      override val viewModelStore = store
    }
    return ViewModelProvider(owner, ViewModelProvider.NewInstanceFactory())
  }

  private val list = ListActivity::class.java
  private val detail = DetailActivity::class.java
  private val stack = VirtualActivityStack().apply { initialize(list) }

  @Test
  fun sharedElementTravelsInBothDirectionsAndRapidNavigationIsIgnored() {
    val root = stack.top
    val push = checkNotNull(stack.push(root.id, detail, "order-15"))
    assertTrue(push.forward)
    assertEquals("order-15", push.sharedKey)
    assertNull(stack.push(root.id, detail, "order-16"))
    assertNull(stack.pop(stack.top.id))
    stack.complete(push)
    assertFalse(stack.canNavigate(root.id))
    assertNull(stack.pop(root.id))
    val pop = checkNotNull(stack.pop(stack.top.id))
    assertFalse(pop.forward)
    assertSame(root, pop.to)
    assertEquals("order-15", pop.sharedKey)
    stack.complete(push)
    assertFalse(stack.canNavigate(root.id))
    stack.complete(pop)
    assertTrue(stack.canNavigate(root.id))
    assertNull(stack.pop(root.id))
  }

  @Test
  fun sameActivityInstancesHaveIndependentResultsAndStores() {
    val first = stack.top
    stack.complete(checkNotNull(stack.push(first.id, list, null)))
    val second = stack.top
    assertNotSame(first.store, second.store)
    stack.complete(checkNotNull(stack.push(second.id, detail, null)))
    val back = checkNotNull(stack.pop(stack.top.id, list, "result"))
    stack.complete(back)
    assertNull(back.sharedKey)
    assertSame(second, stack.top)
    assertEquals("result", second.result)
    assertNull(first.result)
    assertNull(stack.pop(second.id, detail))
  }

  @Test
  fun replaceAndPopToReleaseRemovedModelsOnlyWhenTransitionFinishes() {
    val first = stack.top
    stack.complete(checkNotNull(stack.push(first.id, detail, null)))
    val old = provider(stack.top.store)[TrackedModel::class.java]
    val replace = checkNotNull(stack.push(stack.top.id, detail, null, replace = true))
    assertEquals(0, old.cleared)
    stack.complete(replace)
    assertEquals(1, old.cleared)
    val current = provider(stack.top.store)[TrackedModel::class.java]
    stack.complete(checkNotNull(stack.push(stack.top.id, detail, null)))
    val newest = provider(stack.top.store)[TrackedModel::class.java]
    val pop = checkNotNull(stack.pop(stack.top.id, list, Unit))
    assertEquals(2, pop.removed.size)
    stack.complete(pop)
    stack.complete(pop)
    assertEquals(1, current.cleared)
    assertEquals(1, newest.cleared)
    assertEquals(Unit, first.result)
    assertEquals(1, stack.activities.size)
  }

  @Test
  fun configurationChangeKeepsModelsAndHostRemovalClearsBothSidesOfActiveTransition() {
    val store = ViewModelStore()
    val retained = provider(store)[VirtualActivityStack::class.java]
    retained.initialize(list)
    val root = provider(retained.top.store)[TrackedModel::class.java]
    retained.complete(checkNotNull(retained.push(retained.top.id, detail, null)))
    val order = provider(retained.top.store)[TrackedModel::class.java]
    val restored = provider(store)[VirtualActivityStack::class.java]
    restored.initialize(list)
    assertSame(order, provider(restored.top.store)[TrackedModel::class.java])
    assertEquals(2, restored.activities.size)
    assertEquals(0, order.cleared)
    checkNotNull(restored.pop(restored.top.id))
    store.clear()
    assertEquals(1, order.cleared)
    assertEquals(1, root.cleared)
    assertTrue(restored.activities.isEmpty())
  }

  @Test
  fun onlyTheTopActivityCanResumeAndNoActivityOutlivesTheHost() {
    assertEquals(State.RESUMED, activityState(State.RESUMED, top = true, transitioning = false))
    assertEquals(State.CREATED, activityState(State.RESUMED, top = false, transitioning = false))
    for (top in listOf(false, true)) {
      assertEquals(State.STARTED, activityState(State.RESUMED, top, transitioning = true))
      assertEquals(State.CREATED, activityState(State.CREATED, top, transitioning = true))
      assertEquals(State.DESTROYED, activityState(State.DESTROYED, top, transitioning = false))
    }
    assertEquals(State.STARTED, activityState(State.STARTED, top = true, transitioning = false))
  }
}
