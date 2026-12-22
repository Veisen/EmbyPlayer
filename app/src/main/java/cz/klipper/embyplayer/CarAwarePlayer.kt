package cz.klipper.embyplayer

import android.car.Car
import android.car.drivingstate.CarUxRestrictions
import android.car.drivingstate.CarUxRestrictionsManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture

@OptIn(UnstableApi::class)
class CarAwarePlayer(
    context: Context,
    delegate: Player
) : ForwardingSimpleBasePlayer(delegate) {

    private var shouldPreventPlay = false
    private var pausedByUxRestrictions = false
    private var car: Car? = null
    private var carUxRestrictionsManager: CarUxRestrictionsManager? = null

    init {
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) {
            runCatching {
                val createdCar = Car.createCar(context)
                car = createdCar
                val manager = createdCar.getCarManager(Car.CAR_UX_RESTRICTION_SERVICE) as CarUxRestrictionsManager
                carUxRestrictionsManager = manager
                shouldPreventPlay =
                    manager.currentCarUxRestrictions?.isRequiresDistractionOptimization == true
                invalidateState()

                manager.registerListener { restrictions: CarUxRestrictions ->
                    shouldPreventPlay = restrictions.isRequiresDistractionOptimization
                    if (!shouldPreventPlay && pausedByUxRestrictions) {
                        pausedByUxRestrictions = false
                        handleSetPlayWhenReady(true)
                        invalidateState()
                    } else if (shouldPreventPlay && isPlaying) {
                        pausedByUxRestrictions = true
                        handleSetPlayWhenReady(false)
                        invalidateState()
                    } else {
                        invalidateState()
                    }
                }
            }
        }
    }

    override fun getState(): State {
        val state = super.getState()
        return state.buildUpon()
            .setAvailableCommands(
                state.availableCommands.buildUpon()
                    .removeIf(COMMAND_PLAY_PAUSE, shouldPreventPlay)
                    .build()
            )
            .build()
    }

    override fun handleRelease(): ListenableFuture<*> {
        runCatching { carUxRestrictionsManager?.unregisterListener() }
        runCatching { car?.disconnect() }
        carUxRestrictionsManager = null
        car = null
        return super.handleRelease()
    }
}
