package lib.roy.ktv.navigation

import android.os.Bundle
import lib.roy.ktv.base.VirtualActivity

/** Stable keys are saved independently of class names and release obfuscation. */
interface ActivityRoutes {
  fun key(activity: VirtualActivity): String
  fun supports(key: String, args: Bundle): Boolean
  fun restore(key: String, args: Bundle): VirtualActivity
}
