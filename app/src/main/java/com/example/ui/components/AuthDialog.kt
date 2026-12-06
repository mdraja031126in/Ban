package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.AuthManager
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun AuthDialog(
  onDismiss: () -> Unit,
  onAuthSuccess: (String) -> Unit,
  onSignOut: (() -> Unit)? = null
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val userState by AuthManager.userState.collectAsStateWithLifecycle()

  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .widthIn(max = 420.dp)
        .fillMaxWidth(0.92f)
        .wrapContentHeight(),
      shape = RoundedCornerShape(16.dp),
      color = BlenderPanelSurface,
      tonalElevation = 6.dp
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Box(
              modifier = Modifier
                .size(36.dp)
                .background(BlenderOrange, RoundedCornerShape(10.dp)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                Icons.Default.CloudSync,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
              )
            }
            Column {
              Text(
                text = "IN3D Cloud Account",
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = "Sync scenes, presets & materials across devices",
                color = TextSecondary,
                fontSize = 11.sp
              )
            }
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("btn_auth_close")) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
          }
        }

        if (errorMessage != null) {
          Surface(
            color = BlenderRed.copy(alpha = 0.18f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(Icons.Default.Error, contentDescription = null, tint = BlenderRed, modifier = Modifier.size(18.dp))
              Text(errorMessage ?: "", color = TextPrimary, fontSize = 12.sp)
            }
          }
        }

        if (userState.isAuthenticated) {
          Surface(
            color = BlenderCardBg,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Icon(Icons.Default.AccountCircle, contentDescription = null, tint = BlenderGreen, modifier = Modifier.size(32.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(userState.displayName ?: "Signed In", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(userState.email ?: "Connected with Google", color = TextSecondary, fontSize = 11.sp)
              }
            }
          }

          OutlinedButton(
            onClick = {
              if (onSignOut != null) {
                onSignOut()
              } else {
                AuthManager.signOut(context)
              }
              onDismiss()
            },
            border = BorderStroke(1.dp, BlenderRed.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_auth_sign_out")
          ) {
            Icon(Icons.Default.Logout, contentDescription = null, tint = BlenderRed, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign Out", color = BlenderRed, fontWeight = FontWeight.SemiBold)
          }
        } else {
          Text(
            text = "Continue with your Google account using Android Credential Manager. All local 3D editing also works offline.",
            color = TextSecondary,
            fontSize = 12.sp
          )

          Button(
            onClick = {
              scope.launch {
                isLoading = true
                errorMessage = null
                val res = AuthManager.signInWithGoogle(context)
                isLoading = false
                res.onSuccess { userName ->
                  onAuthSuccess(userName)
                  onDismiss()
                }.onFailure { err ->
                  errorMessage = err.message ?: "Google Sign-In failed"
                }
              }
            },
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_auth_google")
          ) {
            if (isLoading) {
              CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
              Icon(Icons.Default.Login, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Continue with Google", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}
