package com.growstudio.house

import android.app.Activity
import android.os.Bundle
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import com.google.android.filament.Skybox
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import kotlin.math.cos
import kotlin.math.sin
import java.nio.ByteBuffer

class MainActivity : Activity() {
    companion object { init { Utils.init() } }

    private lateinit var viewer: ModelViewer
    private lateinit var controls: TouchControlsView
    private lateinit var player: FloatArray
    private var previousFrame = 0L
    private var framePosted = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (isFinishing || isDestroyed) return
            val dt = if (previousFrame == 0L) 0.016f
                else ((frameTimeNanos - previousFrame) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
            previousFrame = frameTimeNanos

            val look = controls.consumeLook()
            val yaw = player[2]
            val moveX = sin(yaw) * controls.forward + cos(yaw) * controls.strafe
            val moveZ = -cos(yaw) * controls.forward + sin(yaw) * controls.strafe
            NativeScene.step(player, moveX, moveZ, look.first, look.second, dt)

            val x = player[0]
            val z = player[1]
            val pitch = player[3]
            val eyeY = 1.62f
            val dirX = sin(player[2]) * cos(pitch)
            val dirY = sin(pitch)
            val dirZ = -cos(player[2]) * cos(pitch)
            viewer.camera.lookAt(
                x.toDouble(), eyeY.toDouble(), z.toDouble(),
                (x + dirX).toDouble(), (eyeY + dirY).toDouble(), (z + dirZ).toDouble()
            )
            viewer.render(frameTimeNanos)
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        )
        val surface = SurfaceView(this)
        controls = TouchControlsView(this)
        val root = FrameLayout(this)
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        root.addView(controls, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        viewer = ModelViewer(surface, manipulator = null)
        viewer.scene.skybox = Skybox.Builder().color(0.48f, 0.68f, 0.88f, 1.0f).build(viewer.engine)
        viewer.engine.lightManager.setDirection(viewer.light, 0.32, -1.0, -0.28)

        player = NativeScene.createState()
        try {
            val bytes = assets.open("house_scene.glb").use { it.readBytes() }
            viewer.loadModelGlb(ByteBuffer.wrap(bytes))
        } catch (error: Exception) {
            Toast.makeText(this, "Scene asset missing: " + error.message, Toast.LENGTH_LONG).show()
        }
        Choreographer.getInstance().postFrameCallback(frameCallback)
        framePosted = true
    }

    override fun onPause() {
        if (framePosted) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            framePosted = false
        }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::viewer.isInitialized && !framePosted) {
            previousFrame = 0L
            Choreographer.getInstance().postFrameCallback(frameCallback)
            framePosted = true
        }
    }

    override fun onDestroy() {
        if (framePosted) Choreographer.getInstance().removeFrameCallback(frameCallback)
        if (::viewer.isInitialized) viewer.destroyModel()
        super.onDestroy()
    }
}

private class TouchControlsView(context: android.content.Context) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var joystickPointer = -1
    private var lookPointer = -1
    private var centerX = 0f
    private var centerY = 0f
    private var knobX = 0f
    private var knobY = 0f
    private var lastLookX = 0f
    private var lastLookY = 0f
    private var lookDeltaX = 0f
    private var lookDeltaY = 0f
    var forward = 0f
        private set
    var strafe = 0f
        private set

    fun consumeLook(): Pair<Float, Float> {
        val result = Pair(lookDeltaX, lookDeltaY)
        lookDeltaX = 0f
        lookDeltaY = 0f
        return result
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        if (centerX == 0f) {
            centerX = width * 0.16f
            centerY = height * 0.78f
            knobX = centerX
            knobY = centerY
        }
        paint.color = 0x55FFFFFF
        canvas.drawCircle(centerX, centerY, 74f, paint)
        paint.color = 0x99FFFFFF.toInt()
        canvas.drawCircle(knobX, knobY, 34f, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val index = event.actionIndex
        val x = event.getX(index)
        val y = event.getY(index)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (x < width * 0.45f && joystickPointer == -1) {
                    joystickPointer = event.getPointerId(index)
                    centerX = x; centerY = y; knobX = x; knobY = y
                    updateJoystick(x, y)
                } else if (x >= width * 0.45f && lookPointer == -1) {
                    lookPointer = event.getPointerId(index)
                    lastLookX = x; lastLookY = y
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    val px = event.getX(i)
                    val py = event.getY(i)
                    if (id == joystickPointer) updateJoystick(px, py)
                    if (id == lookPointer) {
                        lookDeltaX += (px - lastLookX) * 0.0045f
                        lookDeltaY -= (py - lastLookY) * 0.0045f
                        lastLookX = px; lastLookY = py
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val id = event.getPointerId(index)
                if (id == joystickPointer) {
                    joystickPointer = -1
                    forward = 0f; strafe = 0f
                    knobX = centerX; knobY = centerY
                }
                if (id == lookPointer) lookPointer = -1
                invalidate()
                return true
            }
        }
        return true
    }

    private fun updateJoystick(x: Float, y: Float) {
        val dx = x - centerX
        val dy = y - centerY
        val length = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val scale = minOf(1f, 68f / length)
        knobX = centerX + dx * scale
        knobY = centerY + dy * scale
        strafe = (dx * scale / 68f).coerceIn(-1f, 1f)
        forward = (-dy * scale / 68f).coerceIn(-1f, 1f)
    }
}

private object NativeScene {
    init { System.loadLibrary("house_scene_jni") }
    external fun createState(): FloatArray
    external fun step(state: FloatArray, moveX: Float, moveZ: Float, lookX: Float, lookY: Float, dt: Float)
}
