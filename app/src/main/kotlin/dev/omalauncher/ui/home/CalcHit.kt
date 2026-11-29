package dev.omalauncher.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.omalauncher.R
import dev.omalauncher.ui.EdgeGap
import dev.omalauncher.ui.HomeGap
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.Palette
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.tile
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.pow

/**
 * Above the drawer while the bar holds a calculation, like 12*8,5 or (3+4)^2: its result, which a tap copies.
 * What isn't one (a word, a lone number, a phone number) shows nothing.
 */
@Composable
internal fun CalcHit(
    query: String,
    modifier: Modifier = Modifier,
) {
    // A number written with dashes (079-123-45-67) is one to call, not a subtraction.
    val result =
        remember(query) {
            if (QuickAction.forText(query).firstOrNull()?.kind == QuickAction.Kind.Call) null else Calc.evaluate(query)?.let { Calc.format(it, comma = ',' in query) }
        } ?: return
    val context = LocalContext.current
    var copied by remember(result) { mutableStateOf(false) }
    val copyLabel = stringResource(R.string.calc_copy)
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = EdgeGap, end = EdgeGap, top = HomeGap)
            .heightIn(min = 52.dp)
            .tile()
            .clickable(onClickLabel = copyLabel) {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(result, result))
                copied = true
            }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText("= $result", Modifier.weight(1f), style = Mono.copy(color = Palette.accent, fontSize = TextSize.Title), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(10.dp))
        BasicText(if (copied) stringResource(R.string.calc_copied) else copyLabel, style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small))
    }
}

/**
 * The bar's calculator: + - * / (also × ÷), ^ for powers, % as a hundredth, parentheses, and a comma or a point for
 * decimals. Only what has an operator between two numbers counts, so a phone number or a year isn't one.
 */
internal object Calc {
    /** The value of [text], or null when it isn't a calculation or has no finite result (1/0). */
    fun evaluate(text: String): Double? {
        val s = text.trim()
        if (s.isEmpty() || s.length > 200) return null
        if (s.any { it !in ALLOWED }) return null
        // An operator after a digit or a ")", so "-5", "+41 79 123 45 67" and "42" aren't calculations.
        if (!Regex("[0-9)%]\\s*[-+*/×÷^]\\s*[-+(0-9.,]").containsMatchIn(s)) return null
        return runCatching { Parser(s.replace('×', '*').replace('÷', '/').replace(',', '.')).parse() }.getOrNull()?.takeIf { it.isFinite() }
    }

    /** At most 12 significant digits and no trailing zeros, with a decimal comma when the input used one. */
    fun format(
        value: Double,
        comma: Boolean,
    ): String {
        val plain = BigDecimal(value).round(MathContext(12)).stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }
        return if (comma) plain.replace('.', ',') else plain
    }

    private const val ALLOWED = "0123456789.,+-*/×÷^%() "

    /** Recursive descent: sum of products of powers of signed factors, a factor a number (optionally %) or (sum). */
    private class Parser(
        private val s: String,
    ) {
        private var i = 0

        fun parse(): Double {
            val v = sum()
            skip()
            require(i == s.length)
            return v
        }

        private fun skip() {
            while (i < s.length && s[i] == ' ') i++
        }

        private fun eat(c: Char): Boolean {
            skip()
            if (i < s.length && s[i] == c) {
                i++
                return true
            }
            return false
        }

        private fun sum(): Double {
            var v = product()
            while (true) {
                v =
                    when {
                        eat('+') -> v + product()
                        eat('-') -> v - product()
                        else -> return v
                    }
            }
        }

        private fun product(): Double {
            var v = power()
            while (true) {
                v =
                    when {
                        eat('*') -> v * power()
                        eat('/') -> v / power()
                        else -> return v
                    }
            }
        }

        private fun power(): Double {
            val base = unary()
            // Right to left, as 2^3^2 is 2^9.
            return if (eat('^')) base.pow(power()) else base
        }

        private fun unary(): Double =
            when {
                eat('-') -> -unary()
                eat('+') -> unary()
                else -> factor()
            }

        private fun factor(): Double {
            val v =
                if (eat('(')) {
                    sum().also { require(eat(')')) }
                } else {
                    skip()
                    val start = i
                    while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                    s.substring(start, i).toDouble()
                }
            return if (eat('%')) v / 100 else v
        }
    }
}
