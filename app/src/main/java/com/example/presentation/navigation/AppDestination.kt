package com.example.presentation.navigation

import kotlinx.serialization.Serializable

sealed interface AppDestination {
  @Serializable data object Home : AppDestination

  @Serializable data object Browse : AppDestination

  @Serializable data object StorageAccess : AppDestination

  @Serializable data object Clean : AppDestination

  @Serializable data object Tools : AppDestination

  @Serializable data object Favorites : AppDestination

  @Serializable data object Recent : AppDestination

  @Serializable data object Network : AppDestination

  @Serializable data object Encryption : AppDestination

  @Serializable data object RecycleBin : AppDestination

  @Serializable data object Images : AppDestination

  @Serializable data object Videos : AppDestination

  @Serializable data object Audio : AppDestination

  @Serializable data object Documents : AppDestination

  @Serializable data object Apks : AppDestination

  @Serializable data object Settings : AppDestination
}
