package com.antigravity.skipapp

/** Conservative templates sampled from the user's 1264x2780 Leisu screenshot, 2026-10-23. */
object LeisuVisualMatcher {
    const val WIDTH = 632
    private val skip = arrayOf(
        "000000000000000000000000000000000000000000000",
        "000000000000100100000000000000000000010000000",
        "000111110000100100000000110000000000010000000",
        "000111110000100110000000011000000000010000000",
        "000100010100100110010000001100000000011000000",
        "000100010110100110110000000101111111111110000",
        "000100010010100110100000000000000000010000000",
        "000111110011100111100000000000000000010000000",
        "000001100001100111000001111000110000010000000",
        "000000100000100110000001111000011000010000000",
        "000100100000100110000000001000001100010000000",
        "000100111001100111100000001000000100010000000",
        "000100111110100110110000001000000000010000000",
        "000100100100100110010000001000000000010000000",
        "000100100000100110000000001000000000010000000",
        "000100100001100110000000001000000111110000000",
        "000100100001000110001000011100000111100000000",
        "000111111011000110011000110110000000000000000",
        "001111000110000110010001100011111111111111000",
        "000000001100000011110001000000011111111111000",
        "000000000000000000000000000000000000000000000",
        "000000000000000000000000000000000000000000000",
        "000000000000000000000000000000000000000000000"
    )
    private val footer = arrayOf(
        "000000000000000000000000000000000000000000000000000000010000000000000000000000000000",
        "001111111111111111100000000000000100000000000001000000010000000000000000010000000000",
        "001111111111111111100000000000000100000000000011000000010000000000000000110000000000",
        "000000000010000000000001101111111111111110000001000000010000000001111111111111111110",
        "011111111111111111111001100000000100000000000011000000010000000000000110000000000000",
        "010000000010000000011001100001111111111000000011111111111111111000000100000000011000",
        "010111111010111111011000000111111111111100000011111111111111111000001100000000001100",
        "010111111010111111010001100110001100001100000110000000111000000000111111111111111100",
        "010000000010000000110000100110001100000100001110000001111100000000000000000000000000",
        "010111111010011111110000110110001100000100011110000011010110000000111111111111111100",
        "000111111010111111000000110110001100000101110110000110010010000000111111111111111100",
        "000000000010000000000000110111111111111100000110000110010011000000100000000000000100",
        "001111111111111111100000110001101111000000000110001100010001100000110000000000000100",
        "001111111111111111100000100000011111100000000110011000010000110000111111111111111100",
        "001100000010000000100000100000110101100000000110110000010000110000111111111111111100",
        "001100000010000000100001100011100100110000000110110000010000011000100000000000000100",
        "001111111111111111100001100111000100011000000111100111111111001100111111111111111100",
        "001111111111111111100000101100000100001100000111000111111111000100111111111111111100",
        "001100000010000000100000111000000100000100000110000000010000000000110000000000000100",
        "001100000010000000100000110000000100000000000110000000010000000000110000000000000100",
        "001111111111111111100000011100000000000000000110000000010000000000110000000001100100",
        "000111111111111110000000000111111111111111000110000000010000000000110000000000111100",
        "000000000000000000000000000000000000000000000000000000000000000000000000000000000000",
        "000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
    )
    private val ringX = FloatArray(128) { kotlin.math.cos(it * Math.PI / 64).toFloat() }
    private val ringY = FloatArray(128) { kotlin.math.sin(it * Math.PI / 64).toFloat() }
    private val skipInk = skip.sumOf { row -> row.count { it == '1' } }
    private val skipBackground = skip.size * skip[0].length - skipInk

    /** Positive: screen x/y; negative: geometry(-1), brand(-2), text(-3), ring(-4), ambiguity(-5), white(-6), transparent(-7). */
    @JvmOverloads
    fun find(pixels: IntArray, width: Int, height: Int, evidence: IntArray? = null): Long {
        if (evidence != null) {
            evidence.fill(0)
            evidence[0] = -1
            evidence[5] = Int.MAX_VALUE
        }
        if (width < 316 || height.toLong() * width != pixels.size.toLong() ||
            height.toLong() * 100 / width !in 210L..230L) return -1L
        val quality = inputQuality(pixels, width)
        if (quality != 0) return quality.toLong()
        val normalizedHeight = height * WIDTH / width
        var brandFound = false
        for (dy in -8..8) {
            for (dx in -4..4) {
                val y = normalizedHeight - 160 + dy
                if (red(pixels, width, 210 + dx, y + 19) &&
                    red(pixels, width, 239 + dx, y + 29) &&
                    matches(pixels, width, 261 + dx, y, footer, 2, true)) {
                    brandFound = true
                    break
                }
            }
            if (brandFound) break
        }
        if (!brandFound) return -2L
        var result = 0L
        var glyphFound = false
        var resultX = 0
        var resultY = 0
        // Worker-local scratch; neither shared across callbacks nor allocated on the event path.
        val histogram = IntArray(1532)
        val closest = intArrayOf(0, 0, Int.MAX_VALUE)
        for (y in 50..140) {
            for (x in 540..579) {
                if (!matchesSkip(pixels, width, x, y, histogram, if (result == 0L) evidence else null, closest)) continue
                glyphFound = true
                val cx = x + 22
                val cy = y + 11
                val outline = ring(pixels, width, cx, cy)
                if (outline == 0) continue
                // Several neighboring template placements are one target; distinct targets are ambiguous.
                if (result != 0L && (kotlin.math.abs(cx - resultX) > 6 || kotlin.math.abs(cy - resultY) > 6)) return -5L
                if (result == 0L) {
                    resultX = cx
                    resultY = cy
                    if (evidence != null) {
                        // Successful diagnostics must belong to this button, not an unframed word.
                        evidence[5] = Int.MAX_VALUE
                        matchesSkip(pixels, width, x, y, histogram, evidence, closest)
                    }
                    evidence?.set(11, outline)
                    result = ((cx.toLong() * width / WIDTH) shl 32) or
                            ((cy.toLong() * width / WIDTH) and 0xffffffffL)
                }
            }
        }
        if (result == 0L && evidence != null) {
            matchesSkip(pixels, width, closest[0], closest[1], histogram, evidence, closest, true)
        }
        return if (result != 0L) result else if (glyphFound) -4L else -3L
    }

    private fun matchesSkip(pixels: IntArray, width: Int, x: Int, y: Int,
                            histogram: IntArray, evidence: IntArray?, closest: IntArray,
                            inspect: Boolean = false): Boolean {
        var sum = 0
        var samples = 0
        for (row in skip.indices step 2) for (column in skip[row].indices step 2) {
            if (skip[row][column] != '0') continue
            sum += brightness(pixel(pixels, width, x + column, y + row))
            samples++
        }
        val floor = maxOf(540, sum / samples + 36)
        var absent = 0
        for (row in skip.indices) for (column in skip[row].indices) {
            if (skip[row][column] != '1') continue
            val p = pixel(pixels, width, x + column, y + row)
            val r = p ushr 16 and 255
            val g = p ushr 8 and 255
            val b = p and 255
            if (minOf(r, g, b) < 180 || maxOf(r, g, b) - minOf(r, g, b) >= 70 || r + g + b < floor) absent++
        }
        if (absent < closest[2]) {
            closest[0] = x
            closest[1] = y
            closest[2] = absent
        }
        // Raising the cut cannot recover a missing stroke. Inspect one closest rejected
        // candidate at the end for diagnostics instead of fully scanning every background.
        if (!inspect && absent * 100 > skipInk * 18) return false
        histogram.fill(0)
        var missing = 0
        var wrong = 0
        var low = 765
        var high = 0
        var transparent = 0
        for (row in skip.indices) for (column in skip[row].indices) {
            val color = pixel(pixels, width, x + column, y + row)
            val r = color ushr 16 and 255
            val g = color ushr 8 and 255
            val b = color and 255
            val level = r + g + b
            low = minOf(low, level)
            high = maxOf(high, level)
            if (color ushr 24 != 255) transparent++
            val white = minOf(r, g, b) >= 180 && maxOf(r, g, b) - minOf(r, g, b) < 70
            val ink = skip[row][column] == '1'
            if (white) histogram[level + if (ink) 0 else 766]++
            if (ink) {
                if (!white || level < floor) missing++
            } else if (white && level >= floor) wrong++
        }
        wordEvidence(evidence, x, y, floor, missing, wrong, low, high, transparent)
        if (missing * 100 > skipInk * 18) return false
        if (wrong * 100 <= skipBackground * 12) return true
        // A brighter cut may remove the translucent plate/glow. The same glyph/background
        // error limits must hold at ONE cut; lowering contrast or mixing cuts is forbidden.
        for (cut in floor..764) {
            missing += histogram[cut]
            wrong -= histogram[cut + 766]
            wordEvidence(evidence, x, y, cut + 1, missing, wrong, low, high, transparent)
            if (missing * 100 > skipInk * 18) return false
            if (wrong * 100 <= skipBackground * 12) return true
        }
        return false
    }

    private fun wordEvidence(out: IntArray?, x: Int, y: Int, cut: Int, missing: Int,
                             wrong: Int, low: Int, high: Int, transparent: Int) {
        if (out == null) return
        val score = maxOf(missing * 10000 / (skipInk * 18), wrong * 10000 / (skipBackground * 12))
        if (score >= out[5]) return
        out[0] = x
        out[1] = y
        out[2] = cut
        out[3] = missing
        out[4] = wrong
        out[5] = score
        out[6] = low
        out[7] = high
        out[8] = transparent
        out[9] = skipInk
        out[10] = skipBackground
    }

    private fun brightness(color: Int): Int =
        (color ushr 16 and 255) + (color ushr 8 and 255) + (color and 255)

    private fun inputQuality(pixels: IntArray, width: Int): Int {
        var white = true
        var transparent = true
        for (y in 50..162) for (x in 540..623) {
            val p = pixel(pixels, width, x, y)
            if (p ushr 24 != 0) transparent = false
            if (p ushr 24 != 255 || minOf(p ushr 16 and 255, p ushr 8 and 255, p and 255) < 250) white = false
            if (!white && !transparent) return 0
        }
        return if (transparent) -7 else if (white) -6 else 0
    }

    private fun matches(pixels: IntArray, width: Int, x: Int, y: Int,
                        template: Array<String>, step: Int, gray: Boolean): Boolean {
        // 粉色真机图中背景也达到旧白色门槛；字形还必须明显亮于模板背景区域。
        var whiteFloor = 0
        if (!gray) {
            var sum = 0
            var samples = 0
            for (row in template.indices step 2) for (column in template[row].indices step 2) {
                if (template[row][column] != '0') continue
                val p = pixel(pixels, width, x + column * step, y + row * step)
                sum += (p ushr 16 and 255) + (p ushr 8 and 255) + (p and 255)
                samples++
            }
            whiteFloor = sum / samples + 36
        }
        var ink = 0
        var missingInk = 0
        var background = 0
        var wrongBackground = 0
        for (row in template.indices) {
            val line = template[row]
            for (column in line.indices) {
                val color = pixel(pixels, width, x + column * step, y + row * step)
                val r = color ushr 16 and 255
                val g = color ushr 8 and 255
                val b = color and 255
                val low = minOf(r, g, b)
                val high = maxOf(r, g, b)
                val actual = if (gray) low >= 75 && high <= 205 && high - low < 35
                             else low >= 180 && high - low < 70 && r + g + b >= whiteFloor
                if (line[column] == '1') {
                    ink++
                    if (!actual) missingInk++
                } else {
                    background++
                    if (actual) wrongBackground++
                }
                // Early rejection is deliberately loose; the final check uses the entire glyph.
                if (missingInk > 65 || wrongBackground > 120) return false
            }
        }
        return ink > 0 && missingInk * 100 <= ink * 18 &&
                wrongBackground * 100 <= background * 12
    }

    private fun pixel(pixels: IntArray, width: Int, x: Int, y: Int): Int {
        val sourceX = (x * width + width / 2) / WIDTH
        val sourceY = (y * width + width / 2) / WIDTH
        if (x !in 0 until WIDTH || y < 0 || sourceX !in 0 until width ||
            sourceY !in 0 until pixels.size / width) return 0
        return pixels[sourceY * width + sourceX]
    }

    private fun red(pixels: IntArray, width: Int, x: Int, y: Int): Boolean {
        val p = pixel(pixels, width, x, y)
        return (p ushr 16 and 255) >= 160 && (p ushr 8 and 255) < 140 && (p and 255) < 140
    }

    private fun ring(pixels: IntArray, width: Int, x: Int, y: Int): Int {
        // stage=-4 真机证据：完整文字不能只因进度环青蓝段不足半圈而漏掉。
        // 文字中心附近的小范围圆形细边，必须同时与内、外背景有对比；色块不能替代圆环。
        val height = pixels.size / width * WIDTH / width
        for (dy in -2..2) for (dx in -2..2) for (radius in 28..33) {
            val cx = x + dx
            val cy = y + dy
            if (cx - radius - 5 < 0 || cx + radius + 5 >= WIDTH ||
                cy - radius - 5 < 0 || cy + radius + 5 >= height) continue
            if (ringOutline(pixels, width, cx, cy, radius)) return 1
            if (paleProgressArc(pixels, width, cx, cy, radius)) return 2
        }
        // A real light-background capture has a long cyan arc whose white track is faint.
        // Check this only after preserving all of the earlier full-circle decisions.
        for (dy in -2..2) for (dx in -2..2) for (radius in 28..33) {
            val cx = x + dx
            val cy = y + dy
            if (cx - radius - 5 < 0 || cx + radius + 5 >= WIDTH ||
                cy - radius - 5 < 0 || cy + radius + 5 >= height) continue
            if (faintTrackProgressArc(pixels, width, cx, cy, radius)) return 3
        }
        return 0
    }

    private fun faintTrackProgressArc(pixels: IntArray, width: Int, x: Int, y: Int, radius: Int): Boolean {
        var leading = 0
        var run = 0
        var longest = 0
        var atStart = true
        var darkGaps = 0
        var hits = 0
        var missing = 0
        var whiteTrack = 0
        for (i in 0 until 128) {
            val inside = radialPixel(pixels, width, x, y, radius - 5, i)
            val outside = radialPixel(pixels, width, x, y, radius + 5, i)
            var cyanHit = false
            var paleHit = false
            for (offset in -1..1) {
                val p = radialPixel(pixels, width, x, y, radius + offset, i)
                val r = p ushr 16 and 255
                val g = p ushr 8 and 255
                val b = p and 255
                if (brightness(p) >= maxOf(brightness(inside), brightness(outside)) + 12) paleHit = true
                if (g >= 115 && b >= 140 && g - r >= 35 && b - r >= 45 &&
                    colorDistance(p, inside) >= 75 && colorDistance(p, outside) >= 75) {
                    cyanHit = true
                    break
                }
            }
            if (cyanHit) {
                hits++
                run++
                if (atStart) leading++
            } else {
                if (run > longest) longest = run
                run = 0
                atStart = false
                missing++
                if (paleHit) whiteTrack++
                if (brightness(outside) < 630) darkGaps++
            }
        }
        // Require a continuous > 210-degree thin arc, with a faint white track in its gap.
        val continuous = maxOf(longest, run + leading).coerceAtMost(128)
        return continuous >= 76 && hits - continuous <= 2 && darkGaps <= 2 &&
                whiteTrack * 4 >= missing * 3
    }

    private fun paleProgressArc(pixels: IntArray, width: Int, x: Int, y: Int, radius: Int): Boolean {
        var hits = 0
        var weak = 0
        var first = -1
        var last = -1
        for (sector in 0 until 8) {
            var count = 0
            for (sample in 0 until 16) {
                val i = sector * 16 + sample
                val outside = radialPixel(pixels, width, x, y, radius + 5, i)
                val r = outside ushr 16 and 255
                val g = outside ushr 8 and 255
                val b = outside and 255
                // Only a white exterior can hide the white progress track (real Taobao frame).
                if (minOf(r, g, b) < 235 || maxOf(r, g, b) - minOf(r, g, b) > 25) return false
                val inside = radialPixel(pixels, width, x, y, radius - 5, i)
                for (offset in -1..1) {
                    val p = radialPixel(pixels, width, x, y, radius + offset, i)
                    val pr = p ushr 16 and 255
                    val pg = p ushr 8 and 255
                    val pb = p and 255
                    if (pg >= 115 && pb >= 140 && pg - pr >= 35 && pb - pr >= 45 &&
                        colorDistance(p, inside) >= 75 && colorDistance(p, outside) >= 75) {
                        count++
                        break
                    }
                }
            }
            hits += count
            if (count < 14) {
                if (weak == 0) first = sector
                last = sector
                weak++
            }
        }
        // >=270 degrees of a thin cyan arc, with at most one contiguous missing region.
        return hits >= 96 && (weak <= 1 || weak == 2 && (last - first == 1 || last - first == 7))
    }

    private fun ringOutline(pixels: IntArray, width: Int, x: Int, y: Int, radius: Int): Boolean {
        var hits = 0
        var weakSectors = 0
        var firstWeakSector = -1
        var lastWeakSector = -1
        var legacyCircle = true
        for (sector in 0 until 8) {
            var sectorHits = 0
            for (sample in 0 until 16) {
                val i = sector * 16 + sample
                val inside = radialPixel(pixels, width, x, y, radius - 5, i)
                val outside = radialPixel(pixels, width, x, y, radius + 5, i)
                for (offset in -1..1) {
                    val p = radialPixel(pixels, width, x, y, radius + offset, i)
                    val r = p ushr 16 and 255
                    val g = p ushr 8 and 255
                    val b = p and 255
                    val cyan = g >= 115 && b >= 140 && g - r >= 35 && b - r >= 45
                    // 灰白进度轨道有透明度；红色真机创意上实际为粉白色，通道差约70。
                    val neutral = minOf(r, g, b) >= 135 && maxOf(r, g, b) - minOf(r, g, b) <= 90
                    // 粉色真机图的灰白轨道与背景差约60；青蓝边仍保持75的对比要求。
                    val contrast = if (cyan) 75 else 60
                    if ((cyan || neutral) && colorDistance(p, inside) >= contrast && colorDistance(p, outside) >= contrast) {
                        sectorHits++
                        break
                    }
                }
            }
            if (sectorHits < 12) legacyCircle = false
            if (sectorHits < 14) {
                if (weakSectors == 0) firstWeakSector = sector
                lastWeakSector = sector
                weakSectors++
            }
            hits += sectorHits
        }
        // 真机浅底白弧：115/128点成立，但一个扇区仅3点；允许一处局部证据缺口。
        // 原12/16规则保留；额外容错要求其他扇区>=14/16，只容许最多两个相邻弱扇区。
        val localizedGap = weakSectors <= 1 || weakSectors == 2 &&
                (lastWeakSector - firstWeakSector == 1 || lastWeakSector - firstWeakSector == 7)
        return hits >= 112 && (legacyCircle || localizedGap)
    }

    private fun radialPixel(pixels: IntArray, width: Int, x: Int, y: Int, radius: Int, i: Int): Int =
        pixel(pixels, width, x + kotlin.math.round(ringX[i] * radius).toInt(),
            y + kotlin.math.round(ringY[i] * radius).toInt())

    private fun colorDistance(a: Int, b: Int): Int =
        kotlin.math.abs((a ushr 16 and 255) - (b ushr 16 and 255)) +
        kotlin.math.abs((a ushr 8 and 255) - (b ushr 8 and 255)) +
        kotlin.math.abs((a and 255) - (b and 255))
}

