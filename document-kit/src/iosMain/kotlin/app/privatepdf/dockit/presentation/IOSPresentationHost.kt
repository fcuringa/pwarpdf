@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.privatepdf.dockit.presentation

import kotlinx.cinterop.CValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

class PopoverSource(
    val sourceView: UIView? = null,
    val sourceRect: CValue<CGRect> = CGRectMake(0.0, 0.0, 0.0, 0.0),
    val barButtonItem: UIBarButtonItem? = null,
)

class IOSPresentationHost : PresentationHost {
    private var rootViewController: UIViewController? = null

    override val isAttached: Boolean
        get() = rootViewController != null

    fun attach(controller: UIViewController) {
        rootViewController = controller
    }

    fun detach() {
        rootViewController = null
    }

    suspend fun present(
        controller: UIViewController,
        animated: Boolean = true,
        popoverSource: PopoverSource? = null,
    ): Boolean = withContext(Dispatchers.Main) {
        val presenter = resolveTopmost() ?: return@withContext false

        if (popoverSource != null) {
            val popover = controller.popoverPresentationController
            if (popover != null) {
                popover.sourceView = popoverSource.sourceView
                popover.sourceRect = popoverSource.sourceRect
                popover.barButtonItem = popoverSource.barButtonItem
            }
        }

        presenter.presentViewController(controller, animated = animated, completion = null)
        true
    }

    suspend fun dismiss(
        controller: UIViewController,
        animated: Boolean = true,
    ) = withContext(Dispatchers.Main) {
        controller.dismissViewControllerAnimated(animated, completion = null)
    }

    private fun resolveTopmost(): UIViewController? {
        var current = rootViewController ?: return null
        while (true) {
            val presented = current.presentedViewController ?: break
            current = presented
        }
        return current
    }
}
