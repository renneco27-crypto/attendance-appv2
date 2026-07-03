package com.aclc.attendance

import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.getcapacitor.BridgeActivity
import com.aclc.attendance.security.SecurityManager
import com.aclc.attendance.ui.createBlockingWarningDialog

class MainActivity : BridgeActivity() {

    private inner class NativeBridge {
        @JavascriptInterface
        fun checkDeveloperOptions() {
            try {
                val cr = contentResolver
                val devEnabled = Settings.Global.getInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0)
                val adbEnabled = Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, 0)
                val isEnabled = devEnabled == 1 || adbEnabled == 1
                val js = "window.dispatchEvent(new CustomEvent('nativeBridgeMessage', { detail: { type: 'DEVELOPER_OPTIONS_RESULT', isEnabled: $isEnabled } }))"
                runOnUiThread {
                    val wv = bridge.webView as? WebView
                    wv?.evaluateJavascript(js, null)
                }
            } catch (e: Exception) {
                val wv = bridge.webView as? WebView
                wv?.evaluateJavascript("window.dispatchEvent(new CustomEvent('nativeBridgeMessage', { detail: { type: 'DEVELOPER_OPTIONS_RESULT', isEnabled: false } }))", null)
            }
        }

        @JavascriptInterface
        fun checkMockLocation() {
            try {
                val cr = contentResolver
                val mockEnabled = Settings.Secure.getInt(cr, Settings.Secure.ALLOW_MOCK_LOCATION, 0)
                val js = "window.dispatchEvent(new CustomEvent('nativeBridgeMessage', { detail: { type: 'MOCK_LOCATION_RESULT', isMocked: ${mockEnabled == 1}, platform: 'android' } }))"
                runOnUiThread {
                    val wv = bridge.webView as? WebView
                    wv?.evaluateJavascript(js, null)
                }
            } catch (e: Exception) {
                val wv = bridge.webView as? WebView
                wv?.evaluateJavascript("window.dispatchEvent(new CustomEvent('nativeBridgeMessage', { detail: { type: 'MOCK_LOCATION_RESULT', isMocked: false, platform: 'android' } }))", null)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bridge.webView.addJavascriptInterface(NativeBridge(), "nativeBridge")

        bridge.webView.post {
            val result = SecurityManager.checkAll(this@MainActivity)
            if (result.isBlocking) {
                val dialog = createBlockingWarningDialog(
                    context = this@MainActivity,
                    result = result,
                    onCheckAgain = {
                        val newResult = SecurityManager.checkAll(this@MainActivity)
                        !newResult.isBlocking
                    }
                )
                dialog.show()
            }
        }
    }
}
