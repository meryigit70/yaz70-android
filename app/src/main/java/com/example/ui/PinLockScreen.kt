package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CloudBlueBright
import com.example.ui.theme.CloudBlueDeep
import com.example.ui.theme.CloudBluePrimary
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

object PinValidator {
  const val PIN_LENGTH = 4
  private const val EXPECTED_PIN = "1770"

  fun isValid(input: String): Boolean {
    if (input.length != EXPECTED_PIN.length) return false
    var diff = 0
    for (i in input.indices) {
      diff = diff or (input[i].code xor EXPECTED_PIN[i].code)
    }
    return diff == 0
  }
}

@Composable
fun PinLockScreen(
  onUnlocked: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var enteredPin by remember { mutableStateOf("") }
  var isError by remember { mutableStateOf(false) }
  val shakeOffset = remember { Animatable(0f) }

  LaunchedEffect(isError) {
    if (isError) {
      val pattern = listOf(-18f, 18f, -14f, 14f, -8f, 8f, 0f)
      for (target in pattern) {
        shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 42))
      }
      delay(220L)
      enteredPin = ""
      isError = false
    }
  }

  fun onDigitPressed(digit: String) {
    if (isError || enteredPin.length >= PinValidator.PIN_LENGTH) return
    val updated = enteredPin + digit
    enteredPin = updated

    if (updated.length == PinValidator.PIN_LENGTH) {
      if (PinValidator.isValid(updated)) {
        onUnlocked()
      } else {
        isError = true
      }
    }
  }

  fun onBackspacePressed() {
    if (isError || enteredPin.isEmpty()) return
    enteredPin = enteredPin.dropLast(1)
  }

  fun onClearPressed() {
    if (isError) return
    enteredPin = ""
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .verticalScroll(rememberScrollState())
        .testTag("pin_lock_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Clean royal-blue header emblem
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
          .drawBehind {
            drawRect(
              brush =
                Brush.linearGradient(
                  colors = listOf(CloudBlueDeep, CloudBluePrimary, CloudBlueBright),
                  start = Offset(0f, 0f),
                  end = Offset(size.width, size.height),
                )
            )
            drawCircle(
              color = Color.White.copy(alpha = 0.08f),
              radius = size.width * 0.36f,
              center = Offset(size.width * 0.9f, size.height * 0.2f),
            )
          }
          .statusBarsPadding()
          .padding(horizontal = 24.dp, vertical = 28.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = Color.White.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
          modifier = Modifier.size(56.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = stringResource(R.string.cd_pin_lock_icon),
              tint = Color.White,
              modifier = Modifier.size(28.dp),
            )
          }
        }

        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineMedium,
          color = Color.White,
        )
      }
    }

    Column(
      modifier =
        Modifier.fillMaxWidth()
          .widthIn(max = 360.dp)
          .padding(horizontal = 24.dp, vertical = 28.dp)
          .navigationBarsPadding(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(
          text = stringResource(R.string.pin_prompt_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )

        // 4 PIN Dots
        Row(
          modifier =
            Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
              .testTag("pin_dots_row"),
          horizontalArrangement = Arrangement.spacedBy(18.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          repeat(PinValidator.PIN_LENGTH) { index ->
            val filled = index < enteredPin.length
            val dotColor by
              animateColorAsState(
                targetValue =
                  when {
                    isError -> MaterialTheme.colorScheme.error
                    filled -> MaterialTheme.colorScheme.primary
                    else -> Color.Transparent
                  },
                animationSpec = spring(),
                label = "pinDotColor",
              )
            val borderColor by
              animateColorAsState(
                targetValue =
                  when {
                    isError -> MaterialTheme.colorScheme.error
                    filled -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outline
                  },
                animationSpec = spring(),
                label = "pinDotBorder",
              )

            Surface(
              shape = CircleShape,
              color = dotColor,
              border = BorderStroke(2.dp, borderColor),
              modifier = Modifier.size(18.dp),
              content = {},
            )
          }
        }

        Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
          if (isError) {
            Text(
              text = stringResource(R.string.pin_error_wrong),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.testTag("pin_error_text"),
            )
          }
        }
      }

      // 3x4 Numeric Keypad
      Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        KeypadRow(digits = listOf("1", "2", "3"), onDigit = ::onDigitPressed)
        KeypadRow(digits = listOf("4", "5", "6"), onDigit = ::onDigitPressed)
        KeypadRow(digits = listOf("7", "8", "9"), onDigit = ::onDigitPressed)

        Row(
          horizontalArrangement = Arrangement.spacedBy(20.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Clear button
          Surface(
            onClick = ::onClearPressed,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.size(68.dp).testTag("pin_key_clear"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = "C",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          DigitKeyButton(digit = "0", onClick = { onDigitPressed("0") })

          // Backspace button
          Surface(
            onClick = ::onBackspacePressed,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(68.dp).testTag("pin_key_backspace"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = stringResource(R.string.cd_pin_backspace),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))
    }
  }
}

@Composable
private fun KeypadRow(
  digits: List<String>,
  onDigit: (String) -> Unit,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(20.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    digits.forEach { digit ->
      DigitKeyButton(digit = digit, onClick = { onDigit(digit) })
    }
  }
}

@Composable
private fun DigitKeyButton(
  digit: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    shadowElevation = 1.dp,
    modifier = Modifier.size(68.dp).testTag("pin_key_$digit"),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = digit,
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
          ),
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}
