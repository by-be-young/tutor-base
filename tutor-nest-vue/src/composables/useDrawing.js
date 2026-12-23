// src/composables/useDrawing.js
import { computed, ref, onUnmounted, watch } from 'vue'
import { useRoute } from 'vue-router'

export const PEN_MODE_EPHEMERAL = 'ephemeral'
export const PEN_MODE_PERSISTENT = 'persistent'
const PEN_MODES = new Set([PEN_MODE_EPHEMERAL, PEN_MODE_PERSISTENT])

const INK_COLOR = '#1D4ED8'
const INK_WIDTH = 3
const CLEAR_DELAY = 3000
const FADE_DURATION = 800
const MAX_DPR = 2
// 触控笔点在这些交互控件上时不落墨，避免点工具按钮时留下墨点
const INTERACTIVE_SELECTOR =
    'button, a, input, textarea, select, [contenteditable="true"], [data-annotation-ui]'

function isInteractiveTarget(target) {
    if (typeof Element === 'undefined' || !(target instanceof Element)) return false
    return Boolean(target.closest(INTERACTIVE_SELECTOR))
}

function prepareStrokeStyle(ctx) {
    ctx.strokeStyle = INK_COLOR
    ctx.fillStyle = INK_COLOR
    ctx.lineWidth = INK_WIDTH
    ctx.lineCap = 'round'
    ctx.lineJoin = 'round'
}

/**
 * 触控笔批注画布。
 *
 * 两层画布叠加在页面上方，均只响应 pointerType === 'pen'：
 * - 临时层（ephemeral）：现有行为，停笔约 3 秒后整体淡出；
 * - 常驻层（persistent）：笔迹保留到撤销、一键清空或关闭页面，不提供橡皮擦与保存。
 */
export function useDrawing() {
    const isActive = ref(false)
    const isDrawing = ref(false)
    const penMode = ref(PEN_MODE_EPHEMERAL)
    const strokeCount = ref(0)
    const ephemeralHasInk = ref(false)
    // 是否已识别到触控笔操作：批注工具条首次用笔后才显示
    const hasPenInput = ref(false)
    const canUndo = computed(() => strokeCount.value > 0)
    const canClear = computed(() => strokeCount.value > 0 || ephemeralHasInk.value)

    let persistentCanvas = null
    let persistentCtx = null
    let ephemeralCanvas = null
    let ephemeralCtx = null

    let lastX = 0
    let lastY = 0
    let clearTimer = null
    let fadeId = null
    let fadeStartTime = 0

    let strokes = []
    let currentStroke = null
    let drawingMode = null

    // 事件处理函数的引用（用于清理）
    let pointerDownHandler = null
    let pointerMoveHandler = null
    let pointerUpHandler = null
    let pointerLeaveHandler = null
    let pointerCancelHandler = null
    let touchMoveHandler = null
    let wheelHandler = null
    let gestureStartHandler = null
    let resizeHandler = null
    let blurHandler = null

    function createLayerCanvas(layerName) {
        const layer = document.createElement('canvas')
        layer.dataset.annotationLayer = layerName
        layer.style.position = 'fixed'
        layer.style.top = '0'
        layer.style.left = '0'
        layer.style.width = '100%'
        layer.style.height = '100%'
        layer.style.pointerEvents = 'none'
        // 盖在正文与阅读工具条之上，但低于悬浮按钮、抽屉、弹窗和批注工具条
        layer.style.zIndex = '990'
        layer.style.opacity = '1'
        layer.style.touchAction = 'none'
        return layer
    }

    /**
     * 初始化两块画布：常驻层在下，临时层在上
     */
    function initCanvas() {
        if (persistentCanvas) return

        if (!window.PointerEvent) {
            console.warn('当前浏览器不支持 Pointer Events，绘制功能不可用')
            return
        }

        persistentCanvas = createLayerCanvas('persistent')
        ephemeralCanvas = createLayerCanvas('ephemeral')
        document.body.appendChild(persistentCanvas)
        document.body.appendChild(ephemeralCanvas)
        persistentCtx = persistentCanvas.getContext('2d')
        ephemeralCtx = ephemeralCanvas.getContext('2d')

        resizeCanvas()
        resizeHandler = () => resizeCanvas()
        window.addEventListener('resize', resizeHandler)
    }

    /**
     * 按视口与设备像素比调整两块画布尺寸；常驻笔迹重绘保留，临时笔迹清掉
     */
    function resizeCanvas() {
        if (!persistentCanvas || !ephemeralCanvas) return
        const dpr = Math.min(window.devicePixelRatio || 1, MAX_DPR)
        const width = Math.max(1, Math.round(window.innerWidth * dpr))
        const height = Math.max(1, Math.round(window.innerHeight * dpr))

        for (const [layer, layerCtx] of [
            [persistentCanvas, persistentCtx],
            [ephemeralCanvas, ephemeralCtx]
        ]) {
            layer.width = width
            layer.height = height
            layer.style.width = '100%'
            layer.style.height = '100%'
            if (layerCtx) layerCtx.setTransform(dpr, 0, 0, dpr, 0, 0)
        }

        clearEphemeralLayer()
        redrawPersistent()
    }

    function clearLayerCanvas(layer, layerCtx) {
        if (!layer || !layerCtx) return
        layerCtx.save()
        layerCtx.setTransform(1, 0, 0, 1, 0, 0)
        layerCtx.clearRect(0, 0, layer.width, layer.height)
        layerCtx.restore()
    }

    function drawDot(layerCtx, x, y) {
        if (!layerCtx) return
        prepareStrokeStyle(layerCtx)
        layerCtx.beginPath()
        layerCtx.arc(x, y, INK_WIDTH / 2, 0, Math.PI * 2)
        layerCtx.fill()
    }

    function drawSegment(layerCtx, x0, y0, x1, y1) {
        if (!layerCtx || (x0 === x1 && y0 === y1)) return
        prepareStrokeStyle(layerCtx)
        layerCtx.beginPath()
        layerCtx.moveTo(x0, y0)
        layerCtx.lineTo(x1, y1)
        layerCtx.stroke()
    }

    function drawStroke(layerCtx, stroke) {
        if (!layerCtx || !stroke.length) return
        if (stroke.length === 1) {
            drawDot(layerCtx, stroke[0].x, stroke[0].y)
            return
        }
        prepareStrokeStyle(layerCtx)
        layerCtx.beginPath()
        layerCtx.moveTo(stroke[0].x, stroke[0].y)
        for (let i = 1; i < stroke.length; i++) {
            layerCtx.lineTo(stroke[i].x, stroke[i].y)
        }
        layerCtx.stroke()
    }

    function redrawPersistent() {
        if (!persistentCanvas || !persistentCtx) return
        clearLayerCanvas(persistentCanvas, persistentCtx)
        const visibleStrokes =
            currentStroke && drawingMode === PEN_MODE_PERSISTENT ? [...strokes, currentStroke] : strokes
        for (const stroke of visibleStrokes) {
            drawStroke(persistentCtx, stroke)
        }
    }

    function stopFade() {
        if (fadeId) {
            cancelAnimationFrame(fadeId)
            fadeId = null
        }
        if (ephemeralCanvas && ephemeralCanvas.style.opacity !== '1') {
            ephemeralCanvas.style.opacity = '1'
        }
    }

    function clearEphemeralLayer() {
        stopFade()
        clearTimeout(clearTimer)
        clearTimer = null
        clearLayerCanvas(ephemeralCanvas, ephemeralCtx)
        ephemeralHasInk.value = false
    }

    function clearPersistentLayer() {
        strokes = []
        currentStroke = null
        strokeCount.value = 0
        clearLayerCanvas(persistentCanvas, persistentCtx)
    }

    /**
     * 临时笔淡出：只作用于临时层，不影响常驻笔迹
     */
    function triggerFade() {
        if (fadeId || !ephemeralCanvas) return
        fadeStartTime = performance.now()

        function fadeStep(timestamp) {
            if (!ephemeralCanvas) {
                fadeId = null
                return
            }

            const elapsed = timestamp - fadeStartTime
            const progress = Math.min(elapsed / FADE_DURATION, 1)
            ephemeralCanvas.style.opacity = String(1 - progress)

            if (progress < 1) {
                fadeId = requestAnimationFrame(fadeStep)
            } else {
                clearLayerCanvas(ephemeralCanvas, ephemeralCtx)
                ephemeralCanvas.style.opacity = '1'
                ephemeralHasInk.value = false
                fadeId = null
                clearTimer = null
            }
        }

        fadeId = requestAnimationFrame(fadeStep)
    }

    function resetClearTimer() {
        stopFade()
        clearTimeout(clearTimer)
        clearTimer = setTimeout(triggerFade, CLEAR_DELAY)
    }

    /**
     * 仅允许触控笔绘制
     */
    function allowDrawing(e) {
        return e.pointerType === 'pen'
    }

    function preventPenScroll(e) {
        if (e.pointerType === 'pen') {
            e.preventDefault()
            return false
        }
        return true
    }

    /**
     * 识别触控笔操作：落笔或悬停（pointerType === 'pen'）即视为用过笔
     */
    function detectPenInput(e) {
        if (allowDrawing(e)) hasPenInput.value = true
    }

    function startDraw(e) {
        if (!isActive.value || !allowDrawing(e)) return
        if (e.button !== undefined && e.button !== 0) return
        if (isInteractiveTarget(e.target)) return

        if (isDrawing.value) stopDraw()
        preventPenScroll(e)

        isDrawing.value = true
        drawingMode = penMode.value
        lastX = e.clientX
        lastY = e.clientY

        if (drawingMode === PEN_MODE_PERSISTENT) {
            currentStroke = [{ x: lastX, y: lastY }]
            drawDot(persistentCtx, lastX, lastY)
            return
        }

        clearTimeout(clearTimer)
        stopFade()
        if (ephemeralCanvas) ephemeralCanvas.style.opacity = '1'
        ephemeralHasInk.value = true
        drawDot(ephemeralCtx, lastX, lastY)
        resetClearTimer()
    }

    function draw(e) {
        if (!isDrawing.value || !isActive.value) return
        if (!allowDrawing(e)) {
            stopDraw()
            return
        }

        preventPenScroll(e)
        const x = e.clientX
        const y = e.clientY

        if (drawingMode === PEN_MODE_PERSISTENT) {
            if (!persistentCtx || !currentStroke) return
            drawSegment(persistentCtx, lastX, lastY, x, y)
            currentStroke.push({ x, y })
        } else {
            if (!ephemeralCtx) return
            drawSegment(ephemeralCtx, lastX, lastY, x, y)
            resetClearTimer()
        }

        lastX = x
        lastY = y
    }

    function stopDraw() {
        if (!isDrawing.value) return

        if (drawingMode === PEN_MODE_PERSISTENT && currentStroke) {
            strokes.push(currentStroke)
            strokeCount.value = strokes.length
            currentStroke = null
        } else if (drawingMode === PEN_MODE_EPHEMERAL && ephemeralHasInk.value) {
            // 抬笔后再开始 3 秒淡出计时
            resetClearTimer()
        }

        isDrawing.value = false
        drawingMode = null
    }

    function bindEvents() {
        if (!persistentCanvas) return

        pointerDownHandler = (e) => {
            detectPenInput(e)
            startDraw(e)
        }
        pointerMoveHandler = (e) => {
            detectPenInput(e)
            draw(e)
        }
        pointerUpHandler = () => stopDraw()
        pointerLeaveHandler = () => stopDraw()
        pointerCancelHandler = () => stopDraw()
        blurHandler = () => stopDraw()

        document.addEventListener('pointerdown', pointerDownHandler)
        document.addEventListener('pointermove', pointerMoveHandler)
        document.addEventListener('pointerup', pointerUpHandler)
        document.addEventListener('pointerleave', pointerLeaveHandler)
        document.addEventListener('pointercancel', pointerCancelHandler)
        window.addEventListener('blur', blurHandler)

        touchMoveHandler = (e) => {
            if (isDrawing.value && isActive.value) {
                e.preventDefault()
            }
        }
        document.addEventListener('touchmove', touchMoveHandler, {
            passive: false,
            capture: true
        })

        wheelHandler = (e) => {
            if (isDrawing.value && isActive.value) {
                e.preventDefault()
            }
        }
        document.addEventListener('wheel', wheelHandler, {
            passive: false,
            capture: true
        })

        gestureStartHandler = (e) => {
            if (isDrawing.value && isActive.value) {
                e.preventDefault()
            }
        }
        document.addEventListener('gesturestart', gestureStartHandler, {
            passive: false,
            capture: true
        })
    }

    function unbindEvents() {
        if (pointerDownHandler) {
            document.removeEventListener('pointerdown', pointerDownHandler)
            pointerDownHandler = null
        }
        if (pointerMoveHandler) {
            document.removeEventListener('pointermove', pointerMoveHandler)
            pointerMoveHandler = null
        }
        if (pointerUpHandler) {
            document.removeEventListener('pointerup', pointerUpHandler)
            pointerUpHandler = null
        }
        if (pointerLeaveHandler) {
            document.removeEventListener('pointerleave', pointerLeaveHandler)
            pointerLeaveHandler = null
        }
        if (pointerCancelHandler) {
            document.removeEventListener('pointercancel', pointerCancelHandler)
            pointerCancelHandler = null
        }
        if (blurHandler) {
            window.removeEventListener('blur', blurHandler)
            blurHandler = null
        }
        if (touchMoveHandler) {
            document.removeEventListener('touchmove', touchMoveHandler, { capture: true })
            touchMoveHandler = null
        }
        if (wheelHandler) {
            document.removeEventListener('wheel', wheelHandler, { capture: true })
            wheelHandler = null
        }
        if (gestureStartHandler) {
            document.removeEventListener('gesturestart', gestureStartHandler, { capture: true })
            gestureStartHandler = null
        }
    }

    function destroyCanvas() {
        stopFade()
        clearTimeout(clearTimer)
        clearTimer = null
        fadeId = null
        unbindEvents()

        if (resizeHandler) {
            window.removeEventListener('resize', resizeHandler)
            resizeHandler = null
        }

        for (const layer of [persistentCanvas, ephemeralCanvas]) {
            if (layer && layer.parentNode) {
                layer.parentNode.removeChild(layer)
            }
        }
        persistentCanvas = null
        persistentCtx = null
        ephemeralCanvas = null
        ephemeralCtx = null

        strokes = []
        currentStroke = null
        strokeCount.value = 0
        ephemeralHasInk.value = false
        isDrawing.value = false
        drawingMode = null
        isActive.value = false
        hasPenInput.value = false
    }

    /**
     * 切换画笔：临时笔 / 常驻笔。切换本身不清除已有笔迹。
     */
    function setPenMode(mode) {
        if (!PEN_MODES.has(mode) || penMode.value === mode) return
        if (isDrawing.value) stopDraw()
        penMode.value = mode
    }

    /**
     * 撤销上一笔常驻批注
     */
    function undo() {
        if (!strokes.length) return false
        if (isDrawing.value && drawingMode === PEN_MODE_PERSISTENT) return false
        strokes.pop()
        strokeCount.value = strokes.length
        redrawPersistent()
        return true
    }

    /**
     * 一键清空：同时清掉常驻层与临时层
     */
    function clear() {
        if (isDrawing.value) stopDraw()
        clearPersistentLayer()
        clearEphemeralLayer()
    }

    function activate() {
        if (isActive.value) return

        initCanvas()
        if (!persistentCanvas) return
        bindEvents()
        isActive.value = true
    }

    function deactivate() {
        if (!isActive.value && !persistentCanvas) return

        destroyCanvas()
    }

    onUnmounted(() => {
        deactivate()
    })

    return {
        isActive,
        isDrawing,
        penMode,
        hasPenInput,
        canUndo,
        canClear,
        activate,
        deactivate,
        clear,
        undo,
        setPenMode
    }
}

/**
 * 课件正文页的触控笔批注入口。
 *
 * 判定依据是路由 meta.coursewareSurface（页面是否渲染课件正文），
 * 而不是具体路由名：学员阅读页 /blog/:id、老师预览页 /admin/preview/:id，
 * 以及以后新增的正文承载页只要标记了这个 meta，批注就自动可用。
 * 因此老师从批阅、答案设置、我的课件预览进入正文，行为完全一致。
 */
export function useCoursewareAnnotation() {
    const route = useRoute()
    const drawing = useDrawing()
    const isCoursewareSurface = computed(() => route.meta?.coursewareSurface === true)

    function sync() {
        if (!isCoursewareSurface.value) {
            drawing.deactivate()
            return
        }
        // 换篇、换阅读模式时先擦掉上一篇的笔迹，避免串页
        if (drawing.isActive.value) drawing.clear()
        drawing.activate()
    }

    watch(() => route.fullPath, sync, { immediate: true })

    return {
        ...drawing,
        isCoursewareSurface
    }
}

/** @deprecated 改用 useCoursewareAnnotation；保留别名，避免旧引用失效。 */
export const useDrawingInDetail = useCoursewareAnnotation