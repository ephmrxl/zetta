package ani.dantotsu.media.manga.mangareader

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.viewpager2.widget.ViewPager2

class Swipy @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    var dragDivider: Int = 6
    var vertical = true

    var child: View? = getChildAt(0)
    var canChildScrollCallback: ((direction: Int, vertical: Boolean) -> Boolean)? = null
    var isZoomedCallback: (() -> Boolean)? = null

    var topBeingSwiped: ((Float) -> Unit) = {}
    var onTopSwiped: (() -> Unit) = {}
    var onBottomSwiped: (() -> Unit) = {}
    var bottomBeingSwiped: ((Float) -> Unit) = {}
    var onLeftSwiped: (() -> Unit) = {}
    var leftBeingSwiped: ((Float) -> Unit) = {}
    var onRightSwiped: (() -> Unit) = {}
    var rightBeingSwiped: ((Float) -> Unit) = {}

    companion object {
        private const val INVALID_POINTER = -1
        private const val MAX_TRIGGER_DISTANCE_DP = 132f
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val maxTriggerDistancePx = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        MAX_TRIGGER_DISTANCE_DP,
        context.resources.displayMetrics
    )

    private var activePointerId = INVALID_POINTER
    private var isBeingDragged = false
    private var initialDown = 0f
    private var initialMotion = 0f
    private var canScrollPositive = false
    private var canScrollNegative = false
    private var multiTouchActive = false

    private enum class VerticalPosition { Top, None, Bottom }
    private enum class HorizontalPosition { Left, None, Right }

    private var horizontalPos = HorizontalPosition.None
    private var verticalPos = VerticalPosition.None

    private fun triggerDistance(): Float {
        val screenSize = if (vertical) {
            Resources.getSystem().displayMetrics.heightPixels
        } else {
            Resources.getSystem().displayMetrics.widthPixels
        }
        return (screenSize.toFloat() / dragDivider.coerceAtLeast(1)).coerceAtMost(maxTriggerDistancePx)
    }

    private fun childCanScroll(view: View, direction: Int): Boolean {
        canChildScrollCallback?.let { return it(direction, vertical) }
        val target = if (view is ViewPager2) view.getChildAt(0) ?: view else view
        return if (vertical) target.canScrollVertically(direction) else target.canScrollHorizontally(direction)
    }

    private fun isChildZoomed(): Boolean = isZoomedCallback?.invoke() == true

    private fun updateScrollBounds() {
        val target = child ?: run {
            canScrollPositive = false
            canScrollNegative = false
            return
        }
        canScrollPositive = childCanScroll(target, 1)
        canScrollNegative = childCanScroll(target, -1)
    }

    private fun setChildPosition() {
        updateScrollBounds()
        if (vertical) {
            verticalPos = when {
                !canScrollPositive && !canScrollNegative -> {
                    if (initialDown > Resources.getSystem().displayMetrics.heightPixels / 2f)
                        VerticalPosition.Bottom
                    else
                        VerticalPosition.Top
                }

                !canScrollPositive -> VerticalPosition.Bottom
                !canScrollNegative -> VerticalPosition.Top
                else -> VerticalPosition.None
            }
        } else {
            horizontalPos = when {
                !canScrollPositive && !canScrollNegative -> {
                    if (initialDown > Resources.getSystem().displayMetrics.widthPixels / 2f)
                        HorizontalPosition.Right
                    else
                        HorizontalPosition.Left
                }

                !canScrollPositive -> HorizontalPosition.Right
                !canScrollNegative -> HorizontalPosition.Left
                else -> HorizontalPosition.None
            }
        }
    }

    private fun canChildScroll(): Boolean {
        setChildPosition()
        return if (vertical) verticalPos == VerticalPosition.None
        else horizontalPos == HorizontalPosition.None
    }

    /**
     * Allow single-finger overscroll interception even when a child (RecyclerView, ViewPager2,
     * or GestureFrameLayout) requests disallowIntercept while already at a scroll boundary.
     */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (disallowIntercept && !multiTouchActive && !isChildZoomed()) {
            updateScrollBounds()
            if (!canScrollPositive || !canScrollNegative) {
                super.requestDisallowInterceptTouchEvent(false)
                return
            }
        }
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    private fun onSecondaryPointerUp(ev: MotionEvent) {
        val pointerIndex = ev.actionIndex
        if (ev.getPointerId(pointerIndex) == activePointerId) {
            val newIndex = if (pointerIndex == 0) 1 else 0
            if (newIndex < ev.pointerCount) {
                activePointerId = ev.getPointerId(newIndex)
            }
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!isEnabled || isChildZoomed()) return false

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = ev.getPointerId(0)
                initialDown = if (vertical) ev.getY(0) else ev.getX(0)
                initialMotion = initialDown
                isBeingDragged = false
                multiTouchActive = false
                setChildPosition()
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                multiTouchActive = true
                if (isBeingDragged) {
                    isBeingDragged = false
                    resetSwipes()
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (multiTouchActive || ev.pointerCount > 1 || activePointerId == INVALID_POINTER) {
                    return false
                }
                val pointerIndex = ev.findPointerIndex(activePointerId)
                if (pointerIndex < 0) return false
                val pos = if (vertical) ev.getY(pointerIndex) else ev.getX(pointerIndex)
                if (!canChildScroll()) {
                    startDragging(pos)
                } else {
                    // Track the latest position before reaching an edge so overscroll starts cleanly.
                    initialDown = pos
                }
            }

            MotionEvent.ACTION_POINTER_UP -> onSecondaryPointerUp(ev)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isBeingDragged = false
                multiTouchActive = false
                activePointerId = INVALID_POINTER
                resetSwipes()
            }
        }
        return isBeingDragged
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!isEnabled || isChildZoomed()) return false

        val pointerIndex: Int
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = ev.getPointerId(0)
                initialDown = if (vertical) ev.getY(0) else ev.getX(0)
                initialMotion = initialDown
                isBeingDragged = false
                multiTouchActive = false
                if (canChildScroll()) return false
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                multiTouchActive = true
                if (isBeingDragged) {
                    isBeingDragged = false
                    resetSwipes()
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (multiTouchActive || ev.pointerCount > 1) return false
                pointerIndex = ev.findPointerIndex(activePointerId)
                if (pointerIndex >= 0) {
                    val pos = if (vertical) ev.getY(pointerIndex) else ev.getX(pointerIndex)
                    if (!isBeingDragged) {
                        if (canChildScroll()) return false
                        startDragging(pos)
                    }
                    if (isBeingDragged) handleDrag(pos)
                }
            }

            MotionEvent.ACTION_POINTER_UP -> onSecondaryPointerUp(ev)
            MotionEvent.ACTION_UP -> {
                val wasDragging = isBeingDragged
                isBeingDragged = false
                multiTouchActive = false
                resetSwipes()
                pointerIndex = ev.findPointerIndex(activePointerId)
                if (wasDragging && pointerIndex >= 0) {
                    finishSpinner(
                        if (vertical) ev.getY(pointerIndex) else ev.getX(pointerIndex)
                    )
                }
                activePointerId = INVALID_POINTER
                return false
            }

            MotionEvent.ACTION_CANCEL -> {
                isBeingDragged = false
                multiTouchActive = false
                resetSwipes()
                activePointerId = INVALID_POINTER
                return false
            }
        }
        return true
    }

    private fun startDragging(pos: Float) {
        if (isBeingDragged) return
        val delta = pos - initialDown
        if (!canScrollPositive && !canScrollNegative) {
            if (delta > touchSlop) {
                if (vertical) verticalPos = VerticalPosition.Top else horizontalPos = HorizontalPosition.Left
                initialMotion = initialDown + touchSlop
                isBeingDragged = true
            } else if (delta < -touchSlop) {
                if (vertical) verticalPos = VerticalPosition.Bottom else horizontalPos = HorizontalPosition.Right
                initialMotion = initialDown - touchSlop
                isBeingDragged = true
            }
            return
        }
        val atStartEdge = (vertical && verticalPos == VerticalPosition.Top) ||
            (!vertical && horizontalPos == HorizontalPosition.Left)
        val posDiff = if (atStartEdge) delta else -delta
        if (posDiff > touchSlop) {
            initialMotion = if (atStartEdge) initialDown + touchSlop else initialDown - touchSlop
            isBeingDragged = true
        }
    }

    private fun signedOverscroll(pos: Float): Float {
        val atStartEdge = (vertical && verticalPos == VerticalPosition.Top) ||
            (!vertical && horizontalPos == HorizontalPosition.Left)
        val raw = if (atStartEdge) pos - initialMotion else initialMotion - pos
        return raw.coerceAtLeast(0f)
    }

    private fun handleDrag(pos: Float) {
        val rawDrag = signedOverscroll(pos)
        val progress = rawDrag / triggerDistance()
        parent?.requestDisallowInterceptTouchEvent(true)
        if (vertical) {
            if (verticalPos == VerticalPosition.Top)
                topBeingSwiped.invoke(progress)
            else
                bottomBeingSwiped.invoke(progress)
        } else {
            if (horizontalPos == HorizontalPosition.Left)
                leftBeingSwiped.invoke(progress)
            else
                rightBeingSwiped.invoke(progress)
        }
    }

    private fun resetSwipes() {
        if (vertical) {
            topBeingSwiped.invoke(0f)
            bottomBeingSwiped.invoke(0f)
        } else {
            rightBeingSwiped.invoke(0f)
            leftBeingSwiped.invoke(0f)
        }
    }

    private fun finishSpinner(overscrollDistance: Float) {
        val swipeDistance = signedOverscroll(overscrollDistance)
        if (swipeDistance >= triggerDistance()) {
            if (vertical) {
                if (verticalPos == VerticalPosition.Top)
                    onTopSwiped.invoke()
                else
                    onBottomSwiped.invoke()
            } else {
                if (horizontalPos == HorizontalPosition.Left)
                    onLeftSwiped.invoke()
                else
                    onRightSwiped.invoke()
            }
        }
    }
}
