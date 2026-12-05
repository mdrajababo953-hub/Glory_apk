package com.example.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Lightweight bundled Material vector icons used by the app so we do not ship
 * the entire material-icons-extended library (~2,200 unused icon classes).
 */
object AppIcons {
  private fun vectorIcon(
    name: String,
    autoMirrored: Boolean = false,
    vararg paths: String,
  ): ImageVector {
    val builder = ImageVector.Builder(
      name = name,
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
      autoMirror = autoMirrored,
    )
    val black = SolidColor(Color.Black)
    for (pathData in paths) {
      builder.addPath(pathData = addPathNodes(pathData), fill = black)
    }
    return builder.build()
  }

  val Key: ImageVector by lazy {
    vectorIcon(
      "Key",
      false,
      "M21 10h-8.35C11.83 7.67 9.61 6 7 6c-3.31 0 -6 2.69 -6 6s2.69 6 6 6c2.61 0 4.83 -1.67 5.65 -4H13l2 2l2 -2l2 2l4 -4.04L21 10ZM7 15c-1.65 0 -3 -1.35 -3 -3c0 -1.65 1.35 -3 3 -3s3 1.35 3 3C10 13.65 8.65 15 7 15Z",
    )
  }
  val ErrorOutline: ImageVector by lazy {
    vectorIcon(
      "ErrorOutline",
      false,
      "M11 15h2v2h-2ZM11 7h2v6h-2ZM11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2ZM12 20c-4.42 0 -8 -3.58 -8 -8s3.58 -8 8 -8s8 3.58 8 8s-3.58 8 -8 8Z",
    )
  }
  val VerifiedUser: ImageVector by lazy {
    vectorIcon(
      "VerifiedUser",
      false,
      "M12 1L3 5v6c0 5.55 3.84 10.74 9 12c5.16 -1.26 9 -6.45 9 -12L21 5l-9 -4ZM10 17l-4 -4l1.41 -1.41L10 14.17l6.59 -6.59L18 9l-8 8Z",
    )
  }
  val Campaign: ImageVector by lazy {
    vectorIcon(
      "Campaign",
      false,
      "M18 11v2h4v-2h-4ZM16 17.61c0.96 0.71 2.21 1.65 3.2 2.39c0.4 -0.53 0.8 -1.07 1.2 -1.6c-0.99 -0.74 -2.24 -1.68 -3.2 -2.4c-0.4 0.54 -0.8 1.08 -1.2 1.61ZM20.4 5.6c-0.4 -0.53 -0.8 -1.07 -1.2 -1.6c-0.99 0.74 -2.24 1.68 -3.2 2.4c0.4 0.53 0.8 1.07 1.2 1.6c0.96 -0.72 2.21 -1.65 3.2 -2.4ZM4 9c-1.1 0 -2 0.9 -2 2v2c0 1.1 0.9 2 2 2h1v4h2v-4h1l5 3L13 6L8 9L4 9ZM15.5 12c0 -1.33 -0.58 -2.53 -1.5 -3.35v6.69c0.92 -0.81 1.5 -2.01 1.5 -3.34Z",
    )
  }
  val ContentCopy: ImageVector by lazy {
    vectorIcon(
      "ContentCopy",
      false,
      "M16 1L4 1c-1.1 0 -2 0.9 -2 2v14h2L4 3h12L16 1ZM19 5L8 5c-1.1 0 -2 0.9 -2 2v14c0 1.1 0.9 2 2 2h11c1.1 0 2 -0.9 2 -2L21 7c0 -1.1 -0.9 -2 -2 -2ZM19 21L8 21L8 7h11v14Z",
    )
  }
  val OpenInNew: ImageVector by lazy {
    vectorIcon(
      "OpenInNew",
      true,
      "M19 19H5V5h7V3H5c-1.11 0 -2 0.9 -2 2v14c0 1.1 0.89 2 2 2h14c1.1 0 2 -0.9 2 -2v-7h-2v7ZM14 3v2h3.59l-9.83 9.83l1.41 1.41L19 6.41V10h2V3h-7Z",
    )
  }
  val AdminPanelSettings: ImageVector by lazy {
    vectorIcon(
      "AdminPanelSettings",
      false,
      "M17 11c0.34 0 0.67 0.04 1 0.09V6.27L10.5 3L3 6.27v4.91c0 4.54 3.2 8.79 7.5 9.82c0.55 -0.13 1.08 -0.32 1.6 -0.55C11.41 19.47 11 18.28 11 17C11 13.69 13.69 11 17 11Z",
      "M17 13c-2.21 0 -4 1.79 -4 4c0 2.21 1.79 4 4 4s4 -1.79 4 -4C21 14.79 19.21 13 17 13ZM17 14.38c0.62 0 1.12 0.51 1.12 1.12s-0.51 1.12 -1.12 1.12s-1.12 -0.51 -1.12 -1.12S16.38 14.38 17 14.38ZM17 19.75c-0.93 0 -1.74 -0.46 -2.24 -1.17c0.05 -0.72 1.51 -1.08 2.24 -1.08s2.19 0.36 2.24 1.08C18.74 19.29 17.93 19.75 17 19.75Z",
    )
  }
  val Block: ImageVector by lazy {
    vectorIcon(
      "Block",
      false,
      "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10s10 -4.48 10 -10S17.52 2 12 2ZM4 12c0 -4.42 3.58 -8 8 -8c1.85 0 3.55 0.63 4.9 1.69L5.69 16.9C4.63 15.55 4 13.85 4 12ZM12 20c-1.85 0 -3.55 -0.63 -4.9 -1.69L18.31 7.1C19.37 8.45 20 10.15 20 12c0 4.42 -3.58 8 -8 8Z",
    )
  }
  val WarningAmber: ImageVector by lazy {
    vectorIcon(
      "WarningAmber",
      false,
      "M12 5.99L19.53 19H4.47L12 5.99M12 2L1 21h22L12 2L12 2Z",
      "M13 16l-2 0l0 2l2 0Z",
      "M13 10l-2 0l0 5l2 0Z",
    )
  }
  val PictureInPictureAlt: ImageVector by lazy {
    vectorIcon(
      "PictureInPictureAlt",
      false,
      "M19 11h-8v6h8v-6ZM23 19L23 4.98C23 3.88 22.1 3 21 3L3 3c-1.1 0 -2 0.88 -2 1.98L1 19c0 1.1 0.9 2 2 2h18c1.1 0 2 -0.9 2 -2ZM21 19.02L3 19.02L3 4.97h18v14.05Z",
    )
  }
  val People: ImageVector by lazy {
    vectorIcon(
      "People",
      false,
      "M16 11c1.66 0 2.99 -1.34 2.99 -3S17.66 5 16 5c-1.66 0 -3 1.34 -3 3s1.34 3 3 3ZM8 11c1.66 0 2.99 -1.34 2.99 -3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3ZM8 13c-2.33 0 -7 1.17 -7 3.5L1 19h14v-2.5c0 -2.33 -4.67 -3.5 -7 -3.5ZM16 13c-0.29 0 -0.62 0.02 -0.97 0.05c1.16 0.84 1.97 1.97 1.97 3.45L17 19h6v-2.5c0 -2.33 -4.67 -3.5 -7 -3.5Z",
    )
  }
  val Login: ImageVector by lazy {
    vectorIcon(
      "Login",
      true,
      "M11 7L9.6 8.4l2.6 2.6H2v2h10.2l-2.6 2.6L11 17l5 -5L11 7ZM20 19h-8v2h8c1.1 0 2 -0.9 2 -2V5c0 -1.1 -0.9 -2 -2 -2h-8v2h8V19Z",
    )
  }
  val Logout: ImageVector by lazy {
    vectorIcon(
      "Logout",
      true,
      "M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5 -5ZM4 5h8V3H4c-1.1 0 -2 0.9 -2 2v14c0 1.1 0.9 2 2 2h8v-2H4V5Z",
    )
  }
  val WorkspacePremium: ImageVector by lazy {
    vectorIcon(
      "WorkspacePremium",
      false,
      "M9.68 13.69L12 11.93l2.31 1.76l-0.88 -2.85L15.75 9h-2.84L12 6.19L11.09 9H8.25l2.31 1.84L9.68 13.69ZM20 10c0 -4.42 -3.58 -8 -8 -8s-8 3.58 -8 8c0 2.03 0.76 3.87 2 5.28V23l6 -2l6 2v-7.72C19.24 13.87 20 12.03 20 10ZM12 4c3.31 0 6 2.69 6 6s-2.69 6 -6 6s-6 -2.69 -6 -6S8.69 4 12 4Z",
    )
  }
  val Shield: ImageVector by lazy {
    vectorIcon(
      "Shield",
      false,
      "M12 1L3 5v6c0 5.55 3.84 10.74 9 12c5.16 -1.26 9 -6.45 9 -12V5l-9 -4Z",
    )
  }
  val Timer: ImageVector by lazy {
    vectorIcon(
      "Timer",
      false,
      "M9 1h6v2h-6Z",
      "M19.03 7.39l1.42 -1.42c-0.43 -0.51 -0.9 -0.99 -1.41 -1.41l-1.42 1.42C16.07 4.74 14.12 4 12 4c-4.97 0 -9 4.03 -9 9c0 4.97 4.02 9 9 9s9 -4.03 9 -9C21 10.88 20.26 8.93 19.03 7.39ZM13 14h-2V8h2V14Z",
    )
  }
  val KeyboardReturn: ImageVector by lazy {
    vectorIcon(
      "KeyboardReturn",
      true,
      "M19 7v4H5.83l3.58 -3.59L8 6l-6 6l6 6l1.41 -1.41L5.83 13H21V7Z",
    )
  }
  val CleaningServices: ImageVector by lazy {
    vectorIcon(
      "CleaningServices",
      false,
      "M16 11h-1V3c0 -1.1 -0.9 -2 -2 -2h-2C9.9 1 9 1.9 9 3v8H8c-2.76 0 -5 2.24 -5 5v7h18v-7C21 13.24 18.76 11 16 11ZM19 21h-2v-3c0 -0.55 -0.45 -1 -1 -1s-1 0.45 -1 1v3h-2v-3c0 -0.55 -0.45 -1 -1 -1s-1 0.45 -1 1v3H9v-3c0 -0.55 -0.45 -1 -1 -1s-1 0.45 -1 1v3H5v-5c0 -1.65 1.35 -3 3 -3h8c1.65 0 3 1.35 3 3V21Z",
    )
  }
  val Stop: ImageVector by lazy {
    vectorIcon("Stop", false, "M6 6h12v12H6Z")
  }
  val PersonRemove: ImageVector by lazy {
    vectorIcon(
      "PersonRemove",
      false,
      "M14 8c0 -2.21 -1.79 -4 -4 -4S6 5.79 6 8s1.79 4 4 4S14 10.21 14 8ZM17 10v2h6v-2H17ZM2 18v2h16v-2c0 -2.66 -5.33 -4 -8 -4S2 15.34 2 18Z",
    )
  }
  val RocketLaunch: ImageVector by lazy {
    vectorIcon(
      "RocketLaunch",
      false,
      "M9.19 6.35c-2.04 2.29 -3.44 5.58 -3.57 5.89L2 10.69l4.05 -4.05c0.47 -0.47 1.15 -0.68 1.81 -0.55L9.19 6.35L9.19 6.35ZM11.17 17c0 0 3.74 -1.55 5.89 -3.7c5.4 -5.4 4.5 -9.62 4.21 -10.57c-0.95 -0.3 -5.17 -1.19 -10.57 4.21C8.55 9.09 7 12.83 7 12.83L11.17 17ZM17.65 14.81c-2.29 2.04 -5.58 3.44 -5.89 3.57L13.31 22l4.05 -4.05c0.47 -0.47 0.68 -1.15 0.55 -1.81L17.65 14.81L17.65 14.81ZM9 18c0 0.83 -0.34 1.58 -0.88 2.12C6.94 21.3 2 22 2 22s0.7 -4.94 1.88 -6.12C4.42 15.34 5.17 15 6 15C7.66 15 9 16.34 9 18ZM13 9c0 -1.1 0.9 -2 2 -2s2 0.9 2 2s-0.9 2 -2 2S13 10.1 13 9Z",
    )
  }
  val Link: ImageVector by lazy {
    vectorIcon(
      "Link",
      false,
      "M3.9 12c0 -1.71 1.39 -3.1 3.1 -3.1h4L11 7L7 7c-2.76 0 -5 2.24 -5 5s2.24 5 5 5h4v-1.9L7 15.1c-1.71 0 -3.1 -1.39 -3.1 -3.1ZM8 13h8v-2L8 11v2ZM17 7h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1 -3.1 3.1h-4L13 17h4c2.76 0 5 -2.24 5 -5s-2.24 -5 -5 -5Z",
    )
  }
  val Visibility: ImageVector by lazy {
    vectorIcon(
      "Visibility",
      false,
      "M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27 -3.11 11 -7.5c-1.73 -4.39 -6 -7.5 -11 -7.5ZM12 17c-2.76 0 -5 -2.24 -5 -5s2.24 -5 5 -5s5 2.24 5 5s-2.24 5 -5 5ZM12 9c-1.66 0 -3 1.34 -3 3s1.34 3 3 3s3 -1.34 3 -3s-1.34 -3 -3 -3Z",
    )
  }
  val VisibilityOff: ImageVector by lazy {
    vectorIcon(
      "VisibilityOff",
      false,
      "M12 7c2.76 0 5 2.24 5 5c0 0.65 -0.13 1.26 -0.36 1.83l2.92 2.92c1.51 -1.26 2.7 -2.89 3.43 -4.75c-1.73 -4.39 -6 -7.5 -11 -7.5c-1.4 0 -2.74 0.25 -3.98 0.7l2.16 2.16C10.74 7.13 11.35 7 12 7ZM2 4.27l2.28 2.28l0.46 0.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5c1.55 0 3.03 -0.3 4.38 -0.84l0.42 0.42L19.73 22L21 20.73L3.27 3L2 4.27ZM7.53 9.8l1.55 1.55c-0.05 0.21 -0.08 0.43 -0.08 0.65c0 1.66 1.34 3 3 3c0.22 0 0.44 -0.03 0.65 -0.08l1.55 1.55c-0.67 0.33 -1.41 0.53 -2.2 0.53c-2.76 0 -5 -2.24 -5 -5c0 -0.79 0.2 -1.53 0.53 -2.2ZM11.84 9.02l3.15 3.15l0.02 -0.16c0 -1.66 -1.34 -3 -3 -3l-0.17 0.01Z",
    )
  }
  val AutoAwesome: ImageVector by lazy {
    vectorIcon(
      "AutoAwesome",
      false,
      "M19 9l1.25 -2.75L23 5l-2.75 -1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9ZM11.5 9.5L9 4L6.5 9.5L1 12l5.5 2.5L9 20l2.5 -5.5L17 12l-5.5 -2.5ZM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25 -2.75L23 19l-2.75 -1.25L19 15Z",
    )
  }
  val DeleteOutline: ImageVector by lazy {
    vectorIcon(
      "DeleteOutline",
      false,
      "M6 19c0 1.1 0.9 2 2 2h8c1.1 0 2 -0.9 2 -2L18 7L6 7v12ZM8 9h8v10L8 19L8 9ZM15.5 4l-1 -1h-5l-1 1L5 4v2h14L19 4Z",
    )
  }
  val PhoneAndroid: ImageVector by lazy {
    vectorIcon(
      "PhoneAndroid",
      false,
      "M16 1L8 1C6.34 1 5 2.34 5 4v16c0 1.66 1.34 3 3 3h8c1.66 0 3 -1.34 3 -3L19 4c0 -1.66 -1.34 -3 -3 -3ZM14 21h-4v-1h4v1ZM17.25 18L6.75 18L6.75 4h10.5v14Z",
    )
  }
  val ArrowDownward: ImageVector by lazy {
    vectorIcon(
      "ArrowDownward",
      false,
      "M20 12l-1.41 -1.41L13 16.17V4h-2v12.17l-5.58 -5.59L4 12l8 8l8 -8Z",
    )
  }
  val Public: ImageVector by lazy {
    vectorIcon(
      "Public",
      false,
      "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10s10 -4.48 10 -10S17.52 2 12 2ZM11 19.93c-3.95 -0.49 -7 -3.85 -7 -7.93c0 -0.62 0.08 -1.21 0.21 -1.79L9 15v1c0 1.1 0.9 2 2 2v1.93ZM17.9 17.39c-0.26 -0.81 -1 -1.39 -1.9 -1.39h-1v-3c0 -0.55 -0.45 -1 -1 -1L8 12v-2h2c0.55 0 1 -0.45 1 -1L11 7h2c1.1 0 2 -0.9 2 -2v-0.41c2.93 1.19 5 4.06 5 7.41c0 2.08 -0.8 3.97 -2.1 5.39Z",
    )
  }
  val ArrowBack: ImageVector by lazy {
    vectorIcon(
      "ArrowBack",
      true,
      "M20 11H7.83l5.59 -5.59L12 4l-8 8l8 8l1.41 -1.41L7.83 13H20v-2Z",
    )
  }
  val Tune: ImageVector by lazy {
    vectorIcon(
      "Tune",
      false,
      "M3 17v2h6v-2H3ZM3 5v2h10V5H3ZM13 21v-2h8v-2h-8v-2h-2v6h2ZM7 9v2H3v2h4v2h2V9H7ZM21 13v-2H11v2h10ZM15 9h2V7h4V5h-4V3h-2v6Z",
    )
  }
  val RestartAlt: ImageVector by lazy {
    vectorIcon(
      "RestartAlt",
      false,
      "M12 5V2L8 6l4 4V7c3.31 0 6 2.69 6 6c0 2.97 -2.17 5.43 -5 5.91v2.02c3.95 -0.49 7 -3.85 7 -7.93c0 -4.42 -3.58 -8 -8 -8ZM6 13c0 -1.65 0.67 -3.15 1.76 -4.24L6.34 7.34C4.9 8.79 4 10.79 4 13c0 4.08 3.05 7.44 7 7.93v-2.02C8.17 18.43 6 15.97 6 13Z",
    )
  }
  val GppBad: ImageVector by lazy {
    vectorIcon(
      "GppBad",
      false,
      "M12 2L4 5v6.09c0 5.05 3.41 9.76 8 10.91c4.59 -1.15 8 -5.86 8 -10.91V5l-8 -3ZM15.5 14.09L14.09 15.5L12 13.41L9.91 15.5L8.5 14.09L10.59 12L8.5 9.91L9.91 8.5L12 10.59L14.09 8.5L15.5 9.91L13.41 12L15.5 14.09Z",
    )
  }
  val LockOpen: ImageVector by lazy {
    vectorIcon(
      "LockOpen",
      false,
      "M12 17c1.1 0 2 -0.9 2 -2s-0.9 -2 -2 -2s-2 0.9 -2 2s0.9 2 2 2ZM18 8h-1V6c0 -2.76 -2.24 -5 -5 -5S7 3.24 7 6h1.9c0 -1.71 1.39 -3.1 3.1 -3.1c1.71 0 3.1 1.39 3.1 3.1v2H6c-1.1 0 -2 0.9 -2 2v10c0 1.1 0.9 2 2 2h12c1.1 0 2 -0.9 2 -2V10c0 -1.1 -0.9 -2 -2 -2ZM18 20H6V10h12v10Z",
    )
  }
  val HeadsetMic: ImageVector by lazy {
    vectorIcon(
      "HeadsetMic",
      false,
      "M12 1c-4.97 0 -9 4.03 -9 9v7c0 1.66 1.34 3 3 3h3v-8H5v-2c0 -3.87 3.13 -7 7 -7s7 3.13 7 7v2h-4v8h3c1.66 0 3 -1.34 3 -3v-7c0 -4.97 -4.03 -9 -9 -9Z",
    )
  }
  val Dashboard: ImageVector by lazy {
    vectorIcon(
      "Dashboard",
      false,
      "M3 13h8V3H3v10ZM3 21h8v-6H3v6ZM13 21h8V11h-8v10ZM13 3v6h8V3h-8Z",
    )
  }
  val Palette: ImageVector by lazy {
    vectorIcon(
      "Palette",
      false,
      "M12 3c-4.97 0 -9 4.03 -9 9s4.03 9 9 9c0.83 0 1.5 -0.67 1.5 -1.5c0 -0.39 -0.15 -0.74 -0.39 -1.01c-0.23 -0.26 -0.38 -0.61 -0.38 -0.99c0 -0.83 0.67 -1.5 1.5 -1.5H16c2.76 0 5 -2.24 5 -5c0 -4.42 -4.03 -8 -9 -8ZM6.5 12c-0.83 0 -1.5 -0.67 -1.5 -1.5S5.67 9 6.5 9S8 9.67 8 10.5S7.33 12 6.5 12ZM9.5 8C8.67 8 8 7.33 8 6.5S8.67 5 9.5 5S11 5.67 11 6.5S10.33 8 9.5 8ZM14.5 8c-0.83 0 -1.5 -0.67 -1.5 -1.5S13.67 5 14.5 5S16 5.67 16 6.5S15.33 8 14.5 8ZM17.5 12c-0.83 0 -1.5 -0.67 -1.5 -1.5S16.67 9 17.5 9S19 9.67 19 10.5S18.33 12 17.5 12Z",
    )
  }
  val Bolt: ImageVector by lazy {
    vectorIcon(
      "Bolt",
      false,
      "M11 21h-1l1 -7H7.5c-0.58 0 -0.57 -0.32 -0.38 -0.66c0.19 -0.34 0.05 -0.08 0.07 -0.12C8.48 10.94 10.42 7.54 13 3h1l-1 7h3.5c0.49 0 0.56 0.33 0.47 0.51l-0.07 0.15C12.96 17.55 11 21 11 21Z",
    )
  }
  val Star: ImageVector by lazy {
    vectorIcon(
      "Star",
      false,
      "M12 17.27L18.18 21l-1.64 -7.03L22 9.24l-7.19 -0.61L12 2L9.19 8.63L2 9.24l5.46 4.73L5.82 21Z",
    )
  }
  val AccessTime: ImageVector by lazy {
    vectorIcon(
      "AccessTime",
      false,
      "M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2ZM12 20c-4.42 0 -8 -3.58 -8 -8s3.58 -8 8 -8s8 3.58 8 8s-3.58 8 -8 8ZM12.5 7H11v6l5.25 3.15l0.75 -1.23l-4.5 -2.67Z",
    )
  }
  val GroupAdd: ImageVector by lazy {
    vectorIcon(
      "GroupAdd",
      false,
      "M8 10H5V7H3v3H0v2h3v3h2v-3h3v-2ZM15 12c2.21 0 4 -1.79 4 -4s-1.79 -4 -4 -4c-0.47 0 -0.91 0.1 -1.33 0.24C14.5 5.27 15 6.58 15 8s-0.5 2.73 -1.33 3.76C14.09 11.9 14.53 12 15 12ZM9 12c2.21 0 4 -1.79 4 -4s-1.79 -4 -4 -4s-4 1.79 -4 4s1.79 4 4 4ZM16.62 13.16C17.45 13.89 18 14.84 18 16v2h6v-2c0 -1.94 -3.11 -3.11 -7.38 -2.84ZM9 13c-2.67 0 -8 1.34 -8 4v2h16v-2c0 -2.66 -5.33 -4 -8 -4Z",
    )
  }
  val FormatListNumbered: ImageVector by lazy {
    vectorIcon(
      "FormatListNumbered",
      false,
      "M2 17h2v0.5H3v1h1v0.5H2v1h3v-4H2v1ZM3 8h1V4H2v1h1v3ZM2 11h1.8L2 13.1v0.9h3v-1H3.2L5 10.9V10H2v1ZM7 5v2h14V5H7ZM7 19h14v-2H7v2ZM7 13h14v-2H7v2Z",
    )
  }
  val WrapText: ImageVector by lazy {
    vectorIcon(
      "WrapText",
      true,
      "M4 19h6v-2H4v2ZM20 5H4v2h16V5ZM17 11H4v2h13.25c1.1 0 2 0.9 2 2s-0.9 2 -2 2H15v-2l-3 3l3 3v-2h2c2.21 0 4 -1.79 4 -4s-1.79 -4 -4 -4Z",
    )
  }
}
