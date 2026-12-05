package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CyberViolet
import com.example.ui.theme.DeepGoldSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GoldSpecularBorder
import com.example.ui.theme.ImperialGoldBright
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.RoyalGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun VipAnimatedWingsCrest(
  isVipActive: Boolean,
  wingsEnabled: Boolean,
  rgbSweepBrush: Brush,
  rgbAngle: Float,
  modifier: Modifier = Modifier,
) {
  val transition = rememberInfiniteTransition(label = "vipRoyalWings")
  val flapWave by transition.animateFloat(
    initialValue = -1f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1750, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "wingFlap",
  )
  val glowPulse by transition.animateFloat(
    initialValue = 0.48f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "wingGlow",
  )
  val sparkleOrbit by transition.animateFloat(
    initialValue = 0f,
    targetValue = (2f * PI).toFloat(),
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 3200, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "wingSparkles",
  )

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(106.dp)
      .testTag("vip_wings_hero"),
    contentAlignment = Alignment.Center,
  ) {
    if (wingsEnabled) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height * 0.54f
        val crestRadius = 33.dp.toPx()
        val wingReach = (cx - crestRadius - 6.dp.toPx()).coerceIn(48.dp.toPx(), 126.dp.toPx())

        // Ambient wing aura behind crest
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              (if (isVipActive) ImperialGoldBright else RoyalGold).copy(alpha = 0.24f * glowPulse),
              (if (isVipActive) NeonEmerald else ElectricCyan).copy(alpha = 0.12f * glowPulse),
              Color.Transparent,
            ),
            center = Offset(cx, cy),
            radius = crestRadius * 2.5f,
          ),
          radius = crestRadius * 2.5f,
          center = Offset(cx, cy),
        )

        drawRoyalWingSide(
          side = -1f,
          cx = cx,
          cy = cy,
          crestRadius = crestRadius,
          wingReach = wingReach,
          flapWave = flapWave,
          glowPulse = glowPulse,
          isVipActive = isVipActive,
        )
        drawRoyalWingSide(
          side = 1f,
          cx = cx,
          cy = cy,
          crestRadius = crestRadius,
          wingReach = wingReach,
          flapWave = flapWave,
          glowPulse = glowPulse,
          isVipActive = isVipActive,
        )

        // Subtle orbiting metallic star glints near both wingtips
        val tipLift = flapWave * 6.dp.toPx()
        val leftGlint = Offset(
          x = cx - crestRadius - wingReach * 0.84f + cos(sparkleOrbit) * 4.dp.toPx(),
          y = cy - 22.dp.toPx() - tipLift + sin(sparkleOrbit) * 3.dp.toPx(),
        )
        val rightGlint = Offset(
          x = cx + crestRadius + wingReach * 0.84f - cos(sparkleOrbit) * 4.dp.toPx(),
          y = cy - 22.dp.toPx() - tipLift + sin(sparkleOrbit) * 3.dp.toPx(),
        )
        drawStarSparkle(leftGlint, radius = 4.2.dp.toPx(), color = if (isVipActive) NeonEmerald else ImperialGoldBright, alpha = glowPulse)
        drawStarSparkle(rightGlint, radius = 4.2.dp.toPx(), color = if (isVipActive) ElectricCyan else ImperialGoldBright, alpha = glowPulse)
      }
    }

    Box(
      modifier = Modifier
        .size(72.dp)
        .clip(CircleShape)
        .background(
          Brush.verticalGradient(
            colors = listOf(Color(0xFF2B2009), Color(0xFF0E0A04)),
          ),
          CircleShape,
        )
        .drawBehind {
          val outerR = (size.minDimension / 2f) - 2.dp.toPx()
          val innerR = (outerR - 6.5.dp.toPx()).coerceAtLeast(1f)
          rotate(degrees = rgbAngle, pivot = center) {
            drawCircle(
              brush = rgbSweepBrush,
              radius = outerR,
              style = Stroke(width = 7.dp.toPx()),
              alpha = 0.42f,
            )
            drawCircle(
              brush = rgbSweepBrush,
              radius = outerR,
              style = Stroke(width = 2.6.dp.toPx()),
            )
          }
          rotate(degrees = -rgbAngle * 0.65f, pivot = center) {
            drawCircle(
              brush = Brush.sweepGradient(
                listOf(ChampagneGold, RoyalGold, Color.Transparent, ChampagneGold),
              ),
              radius = innerR,
              style = Stroke(width = 1.6.dp.toPx()),
              alpha = 0.72f,
            )
          }
          drawCircle(
            brush = Brush.verticalGradient(
              colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent, Color.Transparent),
            ),
            radius = innerR - 2.dp.toPx(),
          )
        },
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = AppIcons.WorkspacePremium,
        contentDescription = stringResource(R.string.cd_vip),
        tint = if (isVipActive) ChampagneGold else RoyalGold,
        modifier = Modifier.size(34.dp),
      )
    }
  }
}

private fun DrawScope.drawRoyalWingSide(
  side: Float,
  cx: Float,
  cy: Float,
  crestRadius: Float,
  wingReach: Float,
  flapWave: Float,
  glowPulse: Float,
  isVipActive: Boolean,
) {
  val baseX = cx + side * (crestRadius - 4.dp.toPx())
  val tipScale = listOf(1.00f, 0.87f, 0.72f, 0.56f, 0.40f)
  val baseOffsetsY = listOf(-10f, -3f, 5f, 13f, 20f)
  val tipOffsetsY = listOf(-33f, -18f, -3f, 10f, 22f)
  val bladeHeights = listOf(13f, 11.5f, 10f, 8.5f, 7f)

  val primaryGold = if (isVipActive) ImperialGoldBright else RoyalGold
  val secondaryEdge = if (isVipActive) ElectricCyan else CyberViolet
  val wingFillEnd = if (isVipActive) NeonEmerald else RoyalGold

  for (i in 4 downTo 0) {
    val reach = wingReach * tipScale[i]
    val dynamicLift = flapWave * (7.5f - i * 1.1f).dp.toPx()
    val startY = cy + baseOffsetsY[i].dp.toPx()
    val endX = baseX + side * reach
    val endY = cy + tipOffsetsY[i].dp.toPx() - dynamicLift
    val bladeThick = bladeHeights[i].dp.toPx()

    val featherPath = Path().apply {
      moveTo(baseX, startY - bladeThick * 0.35f)
      cubicTo(
        baseX + side * reach * 0.34f,
        startY - bladeThick * 0.95f - dynamicLift * 0.45f,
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

    val featherBrush = Brush.linearGradient(
      colors = listOf(
        primaryGold.copy(alpha = (0.34f - i * 0.04f) * glowPulse),
        secondaryEdge.copy(alpha = (0.28f - i * 0.03f) * glowPulse),
        wingFillEnd.copy(alpha = 0.42f * glowPulse),
      ),
      start = Offset(baseX, startY),
      end = Offset(endX, endY),
    )

    drawPath(path = featherPath, brush = featherBrush)
    drawPath(
      path = featherPath,
      brush = Brush.linearGradient(
        colors = listOf(
          primaryGold.copy(alpha = 0.88f),
          secondaryEdge.copy(alpha = 0.75f),
        ),
        start = Offset(baseX, startY),
        end = Offset(endX, endY),
      ),
      style = Stroke(
        width = (1.65f - i * 0.16f).dp.toPx(),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
      ),
    )

    // Glowing inner quill spine
    drawLine(
      color = ImperialGoldBright.copy(alpha = (0.55f - i * 0.07f) * glowPulse),
      start = Offset(baseX + side * 4.dp.toPx(), startY),
      end = Offset(endX - side * 6.dp.toPx(), endY),
      strokeWidth = 0.9.dp.toPx(),
      cap = StrokeCap.Round,
    )
  }
}

private fun DrawScope.drawStarSparkle(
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

@Composable
internal fun VipMiniWingFlourish(
  isLeft: Boolean,
  modifier: Modifier = Modifier,
) {
  val transition = rememberInfiniteTransition(label = "vipMiniWing")
  val pulse by transition.animateFloat(
    initialValue = -1f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "miniFlap",
  )

  Canvas(
    modifier = modifier.size(width = 24.dp, height = 14.dp),
  ) {
    val side = if (isLeft) -1f else 1f
    val anchorX = if (isLeft) size.width else 0f
    val cy = size.height * 0.65f
    val reach = size.width * 0.92f
    val lift = pulse * 2.2.dp.toPx()

    listOf(1.0f, 0.72f, 0.46f).forEachIndexed { idx, scale ->
      val r = reach * scale
      val yBase = cy + (idx - 1) * 2.5.dp.toPx()
      val yTip = cy - (5.5f - idx * 3.2f).dp.toPx() - lift * (1f - idx * 0.2f)
      val path = Path().apply {
        moveTo(anchorX, yBase - 1.5.dp.toPx())
        quadraticTo(
          anchorX + side * r * 0.55f,
          yTip - 2.dp.toPx(),
          anchorX + side * r,
          yTip,
        )
        quadraticTo(
          anchorX + side * r * 0.45f,
          yBase + 1.8.dp.toPx(),
          anchorX,
          yBase + 1.5.dp.toPx(),
        )
        close()
      }
      drawPath(
        path = path,
        color = (if (idx == 0) ImperialGoldBright else ElectricCyan).copy(alpha = 0.72f),
      )
    }
  }
}

private data class VipPerkItem(
  val title: String,
  val subtitle: String,
  val icon: ImageVector,
  val accent: Color,
)

@Composable
internal fun VipExclusivePerksGrid(
  vipActive: Boolean,
  modifier: Modifier = Modifier,
) {
  val perks = listOf(
    VipPerkItem("Priority Engine", "Turbo launch & runtime lane", AppIcons.RocketLaunch, ImperialGoldBright),
    VipPerkItem("Royal Wing Shader", "Animated dual wings & RGB aura", AppIcons.AutoAwesome, ElectricCyan),
    VipPerkItem("Macro Command Deck", "Instant custom quick commands", AppIcons.Bolt, NeonEmerald),
    VipPerkItem("Shield Binding", "Server-clock device protection", AppIcons.Shield, CyberViolet),
  )

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (vipActive) "ACTIVE VIP CAPABILITIES" else "VIP LOUNGE SYSTEM PERKS",
        style = MaterialTheme.typography.labelSmall.copy(
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.7.sp,
        ),
        color = if (vipActive) NeonEmerald else RoyalGold,
      )
      Surface(
        color = (if (vipActive) NeonEmerald else RoyalGold).copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(0.8.dp, (if (vipActive) NeonEmerald else RoyalGold).copy(alpha = 0.55f)),
      ) {
        Text(
          text = if (vipActive) "UNLOCKED" else "PRO TIER",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold),
          color = if (vipActive) NeonEmerald else ImperialGoldBright,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
      }
    }

    perks.chunked(2).forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        rowItems.forEach { perk ->
          Surface(
            color = Color(0xD90A0F1B),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
              1.1.dp,
              if (vipActive) perk.accent.copy(alpha = 0.58f) else GoldSpecularBorder.copy(alpha = 0.30f),
            ),
            modifier = Modifier.weight(1f),
          ) {
            Row(
              modifier = Modifier
                .background(
                  Brush.verticalGradient(
                    colors = listOf(
                      perk.accent.copy(alpha = 0.10f),
                      Color.Transparent,
                    ),
                  ),
                )
                .padding(horizontal = 9.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Surface(
                color = perk.accent.copy(alpha = 0.16f),
                shape = CircleShape,
                border = BorderStroke(0.9.dp, perk.accent.copy(alpha = 0.55f)),
                modifier = Modifier.size(30.dp),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                  Icon(
                    imageVector = perk.icon,
                    contentDescription = null,
                    tint = perk.accent,
                    modifier = Modifier.size(15.dp),
                  )
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = perk.title,
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                  ),
                  color = ChampagneGold.copy(alpha = if (vipActive) 0.96f else 0.88f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = perk.subtitle,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}
