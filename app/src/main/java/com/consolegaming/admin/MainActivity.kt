package com.consolegaming.admin

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.consolegaming.admin.ui.AdminRoot
import com.consolegaming.admin.ui.CGTheme

class MainActivity : ComponentActivity() {
    private val vm: AdminViewModel by viewModels()
    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent { CGTheme { AdminRoot(vm, this) } }
    }

    override fun onResume() {
        super.onResume()
        vm.onAppResumed(this)
    }
}
