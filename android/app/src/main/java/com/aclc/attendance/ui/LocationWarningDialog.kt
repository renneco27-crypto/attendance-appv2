package com.aclc.attendance.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.activity.ComponentActivity
import com.aclc.attendance.security.LocationError
import kotlin.math.roundToInt

@Composable
fun LocationWarningContent(
    errorType: LocationError,
    distanceMeters: Double,
    onCheckAgain: () -> Unit,
    onOpenSettings: (() -> Unit)?
) {
    val icon = when (errorType) {
        LocationError.PERMISSION_DENIED -> Icons.Filled.LocationOff
        LocationError.GPS_DISABLED -> Icons.Filled.GpsOff
        LocationError.FIX_FAILED -> Icons.Filled.MyLocation
        LocationError.OUTSIDE_CAMPUS -> Icons.Filled.MyLocation
    }

    val iconBgColor = when (errorType) {
        LocationError.OUTSIDE_CAMPUS -> Color(0xFFFBE9E7)
        else -> Color(0xFFFFF3E0)
    }

    val iconTintColor = when (errorType) {
        LocationError.OUTSIDE_CAMPUS -> Color(0xFFBF360C)
        else -> Color(0xFFE65100)
    }

    val title = when (errorType) {
        LocationError.PERMISSION_DENIED -> "Location Permission Required"
        LocationError.GPS_DISABLED -> "Location is Disabled"
        LocationError.FIX_FAILED -> "Cannot Determine Location"
        LocationError.OUTSIDE_CAMPUS -> "Outside Campus Area"
    }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(iconBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = iconTintColor
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = iconTintColor,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            val message = when (errorType) {
                LocationError.PERMISSION_DENIED ->
                    "This app needs location access to verify you are on campus."
                LocationError.GPS_DISABLED ->
                    "Please enable Location in your device settings to use this app."
                LocationError.FIX_FAILED ->
                    "Could not detect your location. Move to an open area and try again."
                LocationError.OUTSIDE_CAMPUS ->
                    "You are ${distanceMeters.roundToInt()} meters away from ACLC Ormoc Campus.\n\nPlease move within the campus area to use this app."
            }

            Text(
                text = message,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 22.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (onOpenSettings != null) {
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = iconTintColor)
                ) {
                    Text(
                        text = if (errorType == LocationError.PERMISSION_DENIED) "Open App Settings" else "Open Location Settings",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedButton(
                onClick = onCheckAgain,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Check Again",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

fun createLocationWarningDialog(
    context: Context,
    errorType: LocationError,
    distanceMeters: Double,
    onCheckAgain: () -> Boolean
): Dialog {
    val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar).apply {
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )
        window?.setDimAmount(0.6f)
    }

    val composeView = ComposeView(context).apply {
        setViewTreeLifecycleOwner(context as? ComponentActivity)
        setViewTreeViewModelStoreOwner(context as? ComponentActivity)
        setViewTreeSavedStateRegistryOwner(context as? ComponentActivity)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0x99000000)),
                    contentAlignment = Alignment.Center
                ) {
                    LocationWarningContent(
                        errorType = errorType,
                        distanceMeters = distanceMeters,
                        onCheckAgain = {
                            val passed = onCheckAgain()
                            if (passed) dialog.dismiss()
                        },
                        onOpenSettings = when (errorType) {
                            LocationError.PERMISSION_DENIED -> {
                                {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = android.net.Uri.fromParts("package", context.packageName, null)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                }
                            }
                            LocationError.GPS_DISABLED -> {
                                {
                                    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                }
                            }
                            else -> null
                        }
                    )
                }
            }
        }
    }

    dialog.setContentView(composeView)
    return dialog
}
