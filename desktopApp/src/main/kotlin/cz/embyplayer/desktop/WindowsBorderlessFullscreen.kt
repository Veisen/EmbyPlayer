package cz.embyplayer.desktop

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import java.awt.Component
import java.awt.Container
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.awt.Window
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.SwingUtilities

/**
 * True borderless fullscreen toggle for Windows using Win32 styles via JNA.
 * Keeps the window as a regular overlapped frame (no WS_POPUP) and preserves focus
 * on the inner Skiko canvas so keyboard/D-pad navigation keeps working.
 */
internal object WindowsBorderlessFullscreen {
    private const val WS_CAPTION = 0x00C00000
    private const val WS_THICKFRAME = 0x00040000
    private const val WS_MINIMIZEBOX = 0x00020000
    private const val WS_MAXIMIZEBOX = 0x00010000

    private const val WS_EX_DLGMODALFRAME = 0x00000001
    private const val WS_EX_CLIENTEDGE = 0x00000200
    private const val WS_EX_STATICEDGE = 0x00020000

    private const val SWP_NOSIZE = 0x0001
    private const val SWP_NOMOVE = 0x0002
    private const val SWP_NOOWNERZORDER = 0x0200
    private const val SWP_FRAMECHANGED = 0x0020
    private const val SWP_SHOWWINDOW = 0x0040

    private val HWND_TOP = WinDef.HWND(Pointer.createConstant(0))

    private var isFullscreenActive = false
    private var savedStyle = 0
    private var savedExStyle = 0
    private var savedRect: WinDef.RECT? = null
    private var pendingListenerAttached = false

    fun setFullscreen(window: Window, fullscreen: Boolean) {
        if (!window.isDisplayable) {
            if (fullscreen && !pendingListenerAttached) {
                pendingListenerAttached = true
                window.addWindowListener(object : WindowAdapter() {
                    override fun windowOpened(e: WindowEvent?) {
                        window.removeWindowListener(this)
                        pendingListenerAttached = false
                        setFullscreen(window, true)
                    }
                })
            }
            return
        }
        if (fullscreen == isFullscreenActive) return
        if (fullscreen) {
            enter(window)
        } else {
            exit(window)
        }
    }

    private fun restoreCanvasFocus(window: Window, previousOwner: Component?) {
        val focusAction = {
            if (window.isDisplayable) {
                if (window.isFocusableWindow) {
                    window.toFront()
                }
                val target = when {
                    previousOwner != null &&
                        previousOwner !== window &&
                        previousOwner.isDisplayable &&
                        previousOwner.isFocusable &&
                        SwingUtilities.isDescendingFrom(previousOwner, window) -> previousOwner
                    else -> findFirstFocusableChild(window)
                }
                if (target != null) {
                    target.requestFocusInWindow()
                } else {
                    window.requestFocus()
                }
            }
        }
        SwingUtilities.invokeLater(focusAction)
        javax.swing.Timer(120) { focusAction() }.apply {
            isRepeats = false
            start()
        }
    }

    private fun findFirstFocusableChild(container: Container): Component? {
        for (child in container.components) {
            if (child.isVisible && child.isFocusable && child !is Container) {
                return child
            }
            if (child is Container) {
                val found = findFirstFocusableChild(child)
                if (found != null) return found
                if (child.isVisible && child.isFocusable && child.javaClass.name.contains("Skia", ignoreCase = true)) {
                    return child
                }
            }
        }
        return null
    }

    private fun enter(window: Window) {
        runCatching {
            val pointer = Native.getWindowPointer(window) ?: return
            val hwnd = WinDef.HWND(pointer)
            val user32 = User32.INSTANCE
            val prevFocus = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner

            savedStyle = user32.GetWindowLong(hwnd, WinUser.GWL_STYLE)
            savedExStyle = user32.GetWindowLong(hwnd, WinUser.GWL_EXSTYLE)
            val rect = WinDef.RECT()
            if (user32.GetWindowRect(hwnd, rect)) {
                savedRect = rect
            }

            if (window is Frame && window.extendedState != Frame.NORMAL) {
                window.extendedState = Frame.NORMAL
            }

            val monitor = user32.MonitorFromWindow(hwnd, WinUser.MONITOR_DEFAULTTONEAREST)
            val info = WinUser.MONITORINFO()
            if (!user32.GetMonitorInfo(monitor, info).booleanValue()) return
            val rc = info.rcMonitor

            // Strip caption & sizing borders while keeping WS_OVERLAPPED and WS_SYSMENU so AWT focus and Alt+F4 stay intact.
            val borderlessStyle =
                savedStyle and (WS_CAPTION or WS_THICKFRAME or WS_MINIMIZEBOX or WS_MAXIMIZEBOX).inv()
            val borderlessExStyle =
                savedExStyle and (WS_EX_DLGMODALFRAME or WS_EX_CLIENTEDGE or WS_EX_STATICEDGE).inv()

            user32.SetWindowLong(hwnd, WinUser.GWL_STYLE, borderlessStyle)
            user32.SetWindowLong(hwnd, WinUser.GWL_EXSTYLE, borderlessExStyle)
            user32.SetWindowPos(
                hwnd,
                HWND_TOP,
                rc.left,
                rc.top,
                rc.right - rc.left,
                rc.bottom - rc.top,
                SWP_FRAMECHANGED or SWP_NOOWNERZORDER or SWP_SHOWWINDOW
            )
            user32.SetForegroundWindow(hwnd)
            isFullscreenActive = true
            restoreCanvasFocus(window, prevFocus)
        }
    }

    private fun exit(window: Window) {
        runCatching {
            val pointer = Native.getWindowPointer(window) ?: return
            val hwnd = WinDef.HWND(pointer)
            val user32 = User32.INSTANCE
            val prevFocus = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner

            if (savedStyle != 0) {
                user32.SetWindowLong(hwnd, WinUser.GWL_STYLE, savedStyle)
                user32.SetWindowLong(hwnd, WinUser.GWL_EXSTYLE, savedExStyle)
            }
            val rect = savedRect
            if (rect != null && rect.right > rect.left && rect.bottom > rect.top) {
                user32.SetWindowPos(
                    hwnd,
                    HWND_TOP,
                    rect.left,
                    rect.top,
                    rect.right - rect.left,
                    rect.bottom - rect.top,
                    SWP_FRAMECHANGED or SWP_NOOWNERZORDER or SWP_SHOWWINDOW
                )
            } else {
                user32.SetWindowPos(
                    hwnd,
                    HWND_TOP,
                    0,
                    0,
                    0,
                    0,
                    SWP_NOMOVE or SWP_NOSIZE or SWP_FRAMECHANGED or SWP_NOOWNERZORDER or SWP_SHOWWINDOW
                )
            }
            user32.SetForegroundWindow(hwnd)
            isFullscreenActive = false
            restoreCanvasFocus(window, prevFocus)
        }
    }
}
