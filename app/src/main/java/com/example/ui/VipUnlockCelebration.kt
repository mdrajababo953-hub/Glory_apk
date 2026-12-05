package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CyberViolet
import com.example.ui.theme.DeepGoldSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ImperialGoldBright
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalAmber
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun VipUnlockCelebrationOverlay(
  keyId: String?,
  durationLabel: String,
  rgbSweepBrush: Brush,
  onDismiss: () -> Unit,
) {
  AnimatedVisibility(
    visible = !keyId.isNullOrBlank(),
    enter = fadeIn(tween(260)),
    exit = fadeOut(tween(340)),
    modifier = Modifier
      .fillMaxSize()
      .zIndex(50f),
  ) {
    val activeKey = keyId.orEmpty()
    val scope = rememberCoroutineScope()
    var exiting by remember(activeKey) { mutableStateOf(false) }

    val portalOpen = remember(activeKey) { Animatable(0f) }
    val shockwave = remember(activeKey) { Animatable(0f) }
    val crestScale = remember(activeKey) { Animatable(0.45f) }
    val exitZoom = remember(activeKey) { Animatable(1f) }
    val exitAlpha = remember(activeKey) { Animatable(1f) }

    val triggerPortalExit: () -> Unit = {
      if (!exiting) {
        exiting = true
        scope.launch {
          launch {
            exitZoom.animateTo(1.18f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
          }
          exitAlpha.animateTo(0f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
          onDismiss()
        }
      }
    }

    LaunchedEffect(activeKey) {
      portalOpen.snapTo(0f)
      shockwave.snapTo(0f)
      crestScale.snapTo(0.45f)
      exitZoom.snapTo(1f)
      exitAlpha.snapTo(1f)

      launch {
        portalOpen.animateTo(1f, tween(durationMillis = 820, easing = FastOutSlowInEasing))
      }
      launch {
        shockwave.animateTo(1f, tween(durationMillis = 1350, easing = FastOutSlowInEasing))
      }
      crestScale.animateTo(1.10f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
      crestScale.animateTo(1f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
      delay(2_400L)
      triggerPortalExit()
    }

    val infinite = rememberInfiniteTransition(label = "vipUltraEntrance")
    val rgbSpin by infinite.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1650, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "rgbSpin",
    )
    val counterSpin by infinite.animateFloat(
      initialValue = 360f,
      targetValue = 0f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 4600, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "portalRingSpin",
    )
    val wingFlap by infinite.animateFloat(
      initialValue = -1f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "celebrationFlap",
    )
    val rainFlow by infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 2200, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "rainFlow",
    )
    val shimmerOrbit by infinite.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 2700, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "orbitSparkle",
    )

    Box(
      modifier = Modifier
        .fillMaxSize()
        .alpha(exitAlpha.value)
        .scale(exitZoom.value)
        .background(
          Brush.radialGradient(
            colors = listOf(
              Color(0xF5211603),
              Color(0xF5070B19),
              Color(0xFA03050A),
            ),
          ),
        )
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = triggerPortalExit,
        )
        .testTag("vip_unlock_celebration_overlay"),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height * 0.40f
        val maxRingR = size.minDimension * 0.58f
        val openV = portalOpen.value

        // Radial holographic gateway bloom
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              ImperialGoldBright.copy(alpha = 0.34f * openV),
              ElectricCyan.copy(alpha = 0.22f * openV),
              CyberViolet.copy(alpha = 0.14f * openV),
              Color.Transparent,
            ),
            center = Offset(cx, cy),
            radius = maxRingR * 1.25f,
          ),
          radius = maxRingR * 1.25f,
          center = Offset(cx, cy),
        )

        // Concentric rotating cyber-portal geometry rings
        val gateR1 = 110.dp.toPx() * openV
        val gateR2 = 148.dp.toPx() * openV
        if (gateR1 > 4f) {
          rotate(degrees = rgbSpin, pivot = Offset(cx, cy)) {
            drawCircle(
              brush = Brush.sweepGradient(
                listOf(ImperialGoldBright, ElectricCyan, CyberViolet, NeonMagenta, ImperialGoldBright),
                center = Offset(cx, cy),
              ),
              radius = gateR1,
              center = Offset(cx, cy),
              style = Stroke(width = 2.dp.toPx()),
              alpha = 0.48f * openV,
            )
          }
        }
        if (gateR2 > 4f) {
          rotate(degrees = counterSpin, pivot = Offset(cx, cy)) {
            for (seg in 0 until 8) {
              val ang = seg * (PI / 4.0)
              val sx = cx + (gateR2 - 8.dp.toPx()) * cos(ang).toFloat()
              val sy = cy + (gateR2 - 8.dp.toPx()) * sin(ang).toFloat()
              val ex = cx + (gateR2 + 6.dp.toPx()) * cos(ang).toFloat()
              val ey = cy + (gateR2 + 6.dp.toPx()) * sin(ang).toFloat()
              drawLine(
                color = if (seg % 2 == 0) ImperialGoldBright else ElectricCyan,
                start = Offset(sx, sy),
                end = Offset(ex, ey),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
                alpha = 0.65f * openV,
              )
            }
          }
        }

        // Triple expanding prism shockwaves
        val wave1 = shockwave.value
        val wave2 = ((shockwave.value - 0.14f) / 0.86f).coerceIn(0f, 1f)
        val wave3 = ((shockwave.value - 0.28f) / 0.72f).coerceIn(0f, 1f)
        listOf(
          wave1 to ImperialGoldBright,
          wave2 to ElectricCyan,
          wave3 to NeonEmerald,
        ).forEachIndexed { idx, (w, fallbackColor) ->
          if (w > 0f && w < 1f) {
            drawCircle(
              brush = if (idx == 0) {
                Brush.sweepGradient(
                  listOf(ImperialGoldBright, ElectricCyan, NeonMagenta, ImperialGoldBright),
                  center = Offset(cx, cy),
                )
              } else {
                Brush.radialGradient(listOf(fallbackColor, fallbackColor), center = Offset(cx, cy), radius = maxRingR)
              },
              radius = 36.dp.toPx() + maxRingR * (1f - idx * 0.1f) * w,
              center = Offset(cx, cy),
              style = Stroke(width = (4.5f - idx * 0.8f).dp.toPx() * (1f - w)),
              alpha = (1f - w) * (0.88f - idx * 0.14f),
            )
          }
        }

        // Unfurling Royal Cyber-Angel Wings
        val reach = (size.width * 0.37f * openV).coerceIn(22.dp.toPx(), 175.dp.toPx())
        val crestR = 48.dp.toPx()
        drawCelebrationWing(-1f, cx, cy, crestR, reach, wingFlap, openV)
        drawCelebrationWing(1f, cx, cy, crestR, reach, wingFlap, openV)

        // Subtle falling VIP prism color droplets (previewing the upgraded VIP A9X badge power)
        val rainOffsets = listOf(-26f, -10f, 9f, 24f)
        val rainColors = listOf(ElectricCyan, ImperialGoldBright, NeonEmerald, NeonMagenta)
        rainOffsets.forEachIndexed { idx, xDp ->
          val phase = (rainFlow + idx * 0.24f) % 1f
          if (phase in 0.05f..0.80f) {
            val p = (phase - 0.05f) / 0.75f
            val alpha = ((1f - abs(p - 0.4f) * 1.4f) * openV).coerceIn(0f, 0.9f)
            val dx = cx + xDp.dp.toPx()
            val headY = cy + 44.dp.toPx() + p * 54.dp.toPx()
            val tailY = headY - 12.dp.toPx()
            drawLine(
              brush = Brush.verticalGradient(
                listOf(Color.Transparent, rainColors[idx].copy(alpha = alpha)),
                startY = tailY,
                endY = headY,
              ),
              start = Offset(dx, tailY),
              end = Offset(dx, headY),
              strokeWidth = 2.6.dp.toPx(),
              cap = StrokeCap.Round,
            )
            drawCircle(
              color = rainColors[idx].copy(alpha = alpha),
              radius = 2.1.dp.toPx(),
              center = Offset(dx, headY),
            )
          }
        }

        // Orbiting prism stars
        for (i in 0 until 12) {
          val angle = shimmerOrbit + i * (2f * PI.toFloat() / 12f)
          val dist = (88.dp.toPx() + (i % 3) * 28.dp.toPx()) * openV
          val px = cx + cos(angle) * dist
          val py = cy + sin(angle) * dist * 0.72f
          val starColor = when (i % 4) {
            0 -> ImperialGoldBright
            1 -> ElectricCyan
            2 -> NeonEmerald
            else -> NeonMagenta
          }
          drawCelebrationStar(
            center = Offset(px, py),
            radius = (4.6f - (i % 2) * 1.2f).dp.toPx(),
            color = starColor,
            alpha = openV * 0.92f,
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp)
          .scale(crestScale.value)
          .alpha(portalOpen.value.coerceIn(0.2f, 1f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Unified A9X VIP Power Crest with rotating RGB sweep, specular glass dome & golden core
        Box(
          modifier = Modifier
            .size(106.dp)
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(
                colors = listOf(Color(0xFF151D2B), Color(0xFF070B13)),
              ),
              CircleShape,
            )
            .drawBehind {
              val outerR = (size.minDimension / 2f) - 3.dp.toPx()
              val innerR = (outerR - 7.5.dp.toPx()).coerceAtLeast(1f)
              rotate(degrees = rgbSpin, pivot = center) {
                drawCircle(
                  brush = rgbSweepBrush,
                  radius = outerR,
                  style = Stroke(width = 9.dp.toPx()),
                  alpha = 0.56f,
                )
                drawCircle(
                  brush = rgbSweepBrush,
                  radius = outerR,
                  style = Stroke(width = 4.2.dp.toPx()),
                )
                drawCircle(
                  color = ChampagneGold,
                  radius = innerR,
                  style = Stroke(width = 1.6.dp.toPx()),
                  alpha = 0.58f,
                )
              }
              drawCircle(
                brush = Brush.verticalGradient(
                  colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent, Color.Transparent),
                ),
                radius = innerR - 2.dp.toPx(),
              )
            },
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Text(
              text = "A9X",
              style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp,
                fontSize = 28.sp,
              ),
              color = ChampagneGold,
            )
            Box(
              modifier = Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(SignalAmber),
            )
          }
        }

        Surface(
          color = NeonEmerald.copy(alpha = 0.18f),
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.2.dp, NeonEmerald.copy(alpha = 0.78f)),
        ) {
          Text(
            text = stringResource(R.string.vip_active_badge),
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 1.5.sp,
            ),
            color = NeonEmerald,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
          )
        }

        Text(
          text = stringResource(R.string.vip_unlock_celebration_title),
          style = MaterialTheme.typography.headlineSmall.copy(
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.3.sp,
          ),
          color = ImperialGoldBright,
          textAlign = TextAlign.Center,
        )

        Text(
          text = stringResource(R.string.vip_unlock_celebration_sub),
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
          color = ElectricCyan,
          textAlign = TextAlign.Center,
        )

        Surface(
          color = DeepGoldSurface.copy(alpha = 0.94f),
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.5.dp, RoyalGold.copy(alpha = 0.8f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = AppIcons.Key,
              contentDescription = null,
              tint = ImperialGoldBright,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = activeKey,
              fontFamily = JetBrainsMonoFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              color = RoyalGold,
            )
            if (durationLabel.isNotBlank()) {
              Surface(
                color = NeonEmerald.copy(alpha = 0.18f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.8.dp, NeonEmerald.copy(alpha = 0.65f)),
              ) {
                Text(
                  text = durationLabel,
                  fontFamily = JetBrainsMonoFamily,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 11.sp,
                  color = NeonEmerald,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Button(
          onClick = triggerPortalExit,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = RoyalGold,
            contentColor = OnRoyalGold,
          ),
          contentPadding = PaddingValues(horizontal = 26.dp, vertical = 10.dp),
          modifier = Modifier
            .height(48.dp)
            .testTag("vip_celebration_continue_button"),
        ) {
          Icon(
            imageVector = AppIcons.RocketLaunch,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Enter VIP Engine",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
          )
        }
      }
    }
  }
}

private fun DrawScope.drawCelebrationWing(
  side: Float,
  cx: Float,
  cy: Float,
  crestRadius: Float,
  wingReach: Float,
  flapWave: Float,
  alphaScale: Float,
) {
  val baseX = cx + side * (crestRadius - 4.dp.toPx())
  val tipScale = listOf(1.00f, 0.88f, 0.74f, 0.58f, 0.42f)
  val baseOffsetsY = listOf(-12f, -4f, 5f, 14f, 22f)
  val tipOffsetsY = listOf(-44f, -25f, -6f, 13f, 29f)
  val bladeHeights = listOf(16f, 14f, 12f, 10f, 8f)

  for (i in 4 downTo 0) {
    val reach = wingReach * tipScale[i]
    val dynamicLift = flapWave * (9.5f - i * 1.4f).dp.toPx()
    val startY = cy + baseOffsetsY[i].dp.toPx()
    val endX = baseX + side * reach
    val endY = cy + tipOffsetsY[i].dp.toPx() - dynamicLift
    val bladeThick = bladeHeights[i].dp.toPx()

    val featherPath = Path().apply {
      moveTo(baseX, startY - bladeThick * 0.35f)
      cubicTo(
        baseX + side * reach * 0.36f,
        startY - bladeThick - dynamicLift * 0.45f,
        baseX + side * reach * 0.74f,
        endY - bladeThick * 0.52f,
        endX,
        endY,
      )
      cubicTo(
        baseX + side * reach * 0.68f,
        endY + bladeThick * 0.62f,
        baseX + side * reach * 0.28f,
        startY + bladeThick * 0.52f,
        baseX,
        startY + bladeThick * 0.38f,
      )
      close()
    }

    drawPath(
      path = featherPath,
      brush = Brush.linearGradient(
        colors = listOf(
          ImperialGoldBright.copy(alpha = (0.42f - i * 0.05f) * alphaScale),
          ElectricCyan.copy(alpha = (0.34f - i * 0.04f) * alphaScale),
          NeonEmerald.copy(alpha = 0.46f * alphaScale),
        ),
        start = Offset(baseX, startY),
        end = Offset(endX, endY),
      ),
    )
    drawPath(
      path = featherPath,
      brush = Brush.linearGradient(
        colors = listOf(
          ImperialGoldBright.copy(alpha = 0.96f * alphaScale),
          ElectricCyan.copy(alpha = 0.88f * alphaScale),
        ),
        start = Offset(baseX, startY),
        end = Offset(endX, endY),
      ),
      style = Stroke(
        width = (2.1f - i * 0.2f).dp.toPx(),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
      ),
    )
  }
}

private fun DrawScope.drawCelebrationStar(
  center: Offset,
  radius: Float,
  color: Color,
  alpha: Float,
) {
  val path = Path().apply {
    moveTo(center.x, center.y - radius)
    lineTo(center.x + radius * 0.28f, center.y - radius * 0.28f)
    lineTo(center.x + radius, center.y)
    lineTo(center.x + radius * 0.28f, center.y + radius * 0.28f)
    lineTo(center.x, center.y + radius)
    lineTo(center.x - radius * 0.28f, center.y + radius * 0.28f)
    lineTo(center.x - radius, center.y)
    lineTo(center.x - radius * 0.28f, center.y - radius * 0.28f)
    close()
  }
  drawPath(path = path, color = color.copy(alpha = alpha.coerceIn(0f, 1f)))
}
