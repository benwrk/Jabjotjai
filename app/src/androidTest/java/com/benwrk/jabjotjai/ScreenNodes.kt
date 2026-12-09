package com.benwrk.jabjotjai

import android.app.UiAutomation
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Every node in [packageName]'s window on screen, as the app has them now, for a test that drives the
 * app through the accessibility tree as UI Automator does. The window is the active one, or failing
 * that another of the app's: on an API 36 emulator just booted, the dialog saying that System UI was
 * not responding was the active window over Main, and a walk of that window alone found no card.
 * Another of the app's windows does not help there: with that dialog in front, UiAutomation reported
 * only it, the navigation bar and a window with no title, none of the app's, on an API 36 emulator,
 * so no walk found the card. CI closes such a dialog before the tests (`.github/workflows/ci.yml`).
 * UiAutomation reports the windows only once its service info has `FLAG_RETRIEVE_INTERACTIVE_WINDOWS`
 * (`UiAutomation.getWindows` in the API 37.0 sources, read 2026-12-09), and without it gave no active
 * window on an API 36 emulator, so a test sets it first.
 *
 * UiAutomation keeps the nodes it reads in a cache, which the accessibility events it receives correct
 * (`UiAutomation` and `AccessibilityService` in the API 37.0 sources, read 2026-12-09), and a walk of it
 * can give nodes the app no longer has. After Back from the monitor it gave Main's live mark from
 * before the monitor opened, though Main's page had been made again since, in 3 of 8 runs on an API 37
 * emulator, where `refresh` on it said it was gone. On CI's API 36 emulator the live mark the walk gave
 * 4 s after Back had no card that took a click, and stood 128 px right of where it rests on a screen of
 * that size, so it was most likely such a node (run 48098364889). On an API 36 emulator a walk 0.2 s
 * after Back gave Main's live mark without asking the app for a single node, while the monitor was
 * still being read. Why the cache kept them is unconfirmed. So the cache is emptied first and the walk
 * reads the app. UiAutomation can empty it from API 34 (`api-versions.xml`, platform 37.2); the tests
 * run on API 36 and 37.
 *
 * The app answers each request on its main thread, between frames. `getChild(i)` asks for one node;
 * the app then prefetches more under it but sends them apart, and the walk's next request, made as soon
 * as the node comes, cuts that short and leaves what came uncached (`AccessibilityInteractionClient` and
 * `AccessibilityInteractionController` in the API 37.0 sources, read 2026-12-09). With the cache
 * emptied, a walk of Main's 61 nodes took 29 to 36 requests and 7 to 10 s on an API 36 emulator held to
 * one host processor; with that processor also shared with a busy loop, one took 32 s, three of its
 * children came back empty, and the test failed as on CI, whose emulator took up to 3 s for a frame of
 * Main and found no card within the 20 s in any of the three tests (run 48120781953). So each child is
 * asked for with up to 50 of its descendants (`AccessibilityNodeInfo.MAX_NUMBER_OF_PREFETCHED_NODES`),
 * depth first as the walk goes, in the same answer ([BRANCH_AT_ONCE]): on the emulator held to one
 * processor, Main then took 3 to 5 requests and at most 3.3 s.
 *
 * The root comes from the window, which asks the app for it alone: `AccessibilityWindowInfo.getRoot`
 * bypasses the cache, and `AccessibilityInteractionClient` asks for nothing more with a request that
 * does (the API 37.0 sources, read 2026-12-09); `rootInActiveWindow` prefetches. The app answers a
 * request that reaches it while it prefetches for another, and whose node it has among those, as one
 * node, which a request for a branch cannot take (`getSatisfiedRequestInPrefetch` in the controller):
 * asked for so under `rootInActiveWindow`'s root, a child came back so in every test on that emulator,
 * which [branch] takes as none.
 */
fun UiAutomation.nodesOnScreen(packageName: String): List<AccessibilityNodeInfo> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) clearCache()
    val root = windows.sortedByDescending { it.isActive }.firstNotNullOfOrNull { window -> window.root?.takeIf { it.packageName == packageName } }
        ?: return emptyList()
    val found = mutableListOf<AccessibilityNodeInfo>()
    fun walk(node: AccessibilityNodeInfo) {
        found += node
        for (i in 0 until node.childCount) branch(node, i)?.let(::walk)
    }
    walk(root)
    return found
}

/**
 * [node]'s child at [index] with its descendants ([BRANCH_AT_ONCE]), or null if the app gives none. On
 * a debuggable build, as every emulator image is, the client checks each answer for a branch and throws
 * a NullPointerException where it holds no node: where the child was gone by the time the app came to
 * it, or where the app answered with a lone node (see [nodesOnScreen]). A release build returns no node
 * for either (`findAccessibilityNodeInfoByAccessibilityId`, and
 * `checkFindAccessibilityNodeInfoResultIntegrity` run only `if (Build.IS_DEBUGGABLE)`, in
 * `AccessibilityInteractionClient` in the API 37.0 sources, read 2026-12-09), and so does this, as a
 * walk does for a child that has gone. It threw so in a walk just after Back, for children of the page
 * going away: in 1 of 3 tests on an API 37 emulator, and in 4 of 5 runs on an API 36 one.
 */
private fun branch(node: AccessibilityNodeInfo, index: Int): AccessibilityNodeInfo? = try {
    node.getChild(index, BRANCH_AT_ONCE)
} catch (e: NullPointerException) {
    if (e.stackTrace.none { it.methodName == "checkFindAccessibilityNodeInfoResultIntegrity" }) throw e
    Log.w(TAG, "child $index of ${node.className} came back as none", e)
    null
}

private const val TAG = "ScreenNodes"

/** How [nodesOnScreen] asks for a child: with its descendants, depth first as the walk goes, in the same answer. */
private const val BRANCH_AT_ONCE = AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_DEPTH_FIRST or AccessibilityNodeInfo.FLAG_PREFETCH_UNINTERRUPTIBLE
