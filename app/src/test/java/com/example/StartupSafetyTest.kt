package com.example

import com.example.auth.AuthManager
import com.example.viewmodel.StudioViewModel
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupSafetyTest {

  @Test
  fun authManagerCurrentUserDoesNotCrashWhenFirebaseUninitialized() {
    val user = AuthManager.currentUser
    assertNull("Expected null when FirebaseApp is not initialized", user)
  }

  @Test
  fun authManagerSignOutDoesNotCrashWhenFirebaseUninitialized() {
    AuthManager.signOut()
  }

  @Test
  fun studioViewModelInitializesDefaultSceneSafely() {
    val vm = StudioViewModel()
    assertTrue("Default scene should load initial objects", vm.objects.value.isNotEmpty())
    assertNotNull("VFX snapshot should be initialized", vm.vfxSnapshot.value)
  }
}
