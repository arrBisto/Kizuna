package com.kizuna.agent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.kizuna.agent.service.KizunaForegroundService
import com.kizuna.agent.state.KizunaRoute
import com.kizuna.agent.state.KizunaViewModel

/**
 * Core KIZUNA hardware host activity helper managing Persistent Foreground Service,
 * USB-C OTG device attach events, and ASUS ROG Phone 5s AirTrigger key shortcuts.
 */
abstract class KizunaHostActivity : ComponentActivity() {

    protected lateinit var kizunaViewModel: KizunaViewModel

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED ||
                intent?.action == ACTION_USB_PERMISSION
            ) {
                val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                if (device != null) {
                    kizunaViewModel.runLabNet()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        kizunaViewModel = ViewModelProvider(this)[KizunaViewModel::class.java]

        val fgsIntent = Intent(this, KizunaForegroundService::class.java)
        runCatching { ContextCompat.startForegroundService(this, fgsIntent) }

        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(usbReceiver, filter)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // ASUS ROG Phone 5s Ultrasonic AirTrigger shortcut: toggles continuous duplex mic loop
        if (keyCode == KeyEvent.KEYCODE_BUTTON_R1 ||
            keyCode == KeyEvent.KEYCODE_BUTTON_L1 ||
            keyCode == KeyEvent.KEYCODE_F1
        ) {
            kizunaViewModel.toggleDuplexMicLock()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_HOME) {
            kizunaViewModel.navigate(KizunaRoute.LAUNCHER)
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(usbReceiver) }
        super.onDestroy()
    }

    companion object {
        const val ACTION_USB_PERMISSION = "com.kizuna.agent.USB_PERMISSION"
    }
}
