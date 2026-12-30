package com.dhikr.audio.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import com.dhikr.audio.R
import com.dhikr.audio.databinding.DialogQiblaCompassBinding
import com.dhikr.audio.prayer.PrayerPrefs
import com.dhikr.audio.prayer.PrayerTimesCalculator
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlin.math.roundToInt

/**
 * Live GPS Qibla Compass BottomSheet using hardware Rotation Vector (with Accel+Magnetometer fallback)
 * and GeomagneticField magnetic declination correction for True North accuracy.
 */
class QiblaBottomSheetDialog(
    private val context: Context,
    private val onRequestGpsRefresh: () -> Unit
) : SensorEventListener {

    private val prefs = PrayerPrefs(context)
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val binding = DialogQiblaCompassBinding.inflate(LayoutInflater.from(context))
    private val dialog = BottomSheetDialog(context)

    private var rotationSensor: Sensor? = null
    private var accelSensor: Sensor? = null
    private var magnetSensor: Sensor? = null

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val lastAccel = FloatArray(3)
    private val lastMagnet = FloatArray(3)
    private var hasAccel = false
    private var hasMagnet = false

    private var smoothedAzimuth = 0f
    private var initializedAzimuth = false
    private var wasAligned = false
    private var qiblaBearing = 136f
    private var declinationDeg = 0f

    fun show() {
        dialog.setContentView(binding.root)
        refreshCoordinates()

        binding.btnQiblaRefreshGps.setOnClickListener {
            onRequestGpsRefresh()
            dialog.dismiss()
        }

        dialog.setOnDismissListener {
            sensorManager.unregisterListener(this)
        }

        registerSensors()
        dialog.show()
    }

    private fun refreshCoordinates() {
        val lat = prefs.latitude
        val lng = prefs.longitude
        val info = PrayerTimesCalculator.calculateQibla(lat, lng)
        qiblaBearing = info.bearingDegrees.toFloat()

        val geo = GeomagneticField(lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis())
        declinationDeg = geo.declination

        binding.tvQiblaDialogMeta.text = context.getString(
            R.string.qibla_card_desc,
            info.bearingDegrees.roundToInt(),
            info.distanceKm.roundToInt()
        )
        binding.qiblaCompassView.updateAngles(smoothedAzimuth, qiblaBearing)
    }

    private fun registerSensors() {
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI)
            return
        }

        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (accelSensor != null && magnetSensor != null) {
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
            sensorManager.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            binding.tvQiblaAlignStatus.text = context.getString(
                R.string.qibla_no_sensor,
                qiblaBearing.roundToInt()
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        var rawAzimuth: Float? = null

        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                rawAzimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
            }

            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, lastAccel, 0, 3)
                hasAccel = true
                if (hasMagnet && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    rawAzimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                }
            }

            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, lastMagnet, 0, 3)
                hasMagnet = true
                if (hasAccel && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    rawAzimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                }
            }
        }

        val az = rawAzimuth ?: return
        val trueAzimuth = ((az + declinationDeg) % 360f + 360f) % 360f

        if (!initializedAzimuth) {
            smoothedAzimuth = trueAzimuth
            initializedAzimuth = true
        } else {
            var delta = trueAzimuth - smoothedAzimuth
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            smoothedAzimuth = ((smoothedAzimuth + delta * 0.18f) % 360f + 360f) % 360f
        }

        binding.qiblaCompassView.updateAngles(smoothedAzimuth, qiblaBearing)
        val aligned = binding.qiblaCompassView.isAlignedToQibla()
        if (aligned && !wasAligned) {
            binding.qiblaCompassView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        wasAligned = aligned

        binding.tvQiblaAlignStatus.setText(
            if (aligned) R.string.qibla_aligned_status else R.string.qibla_turn_status
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
