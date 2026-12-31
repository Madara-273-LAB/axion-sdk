/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.deviceinfo

/** The names in the shops, the chips themselves only know their numbers. */
private val CHIPS =
    mapOf(
        "SDM660" to "Snapdragon 660",
        "SDM670" to "Snapdragon 670",
        "SDM710" to "Snapdragon 710",
        "SDM845" to "Snapdragon 845",
        "MSM8998" to "Snapdragon 835",
        "SM4375" to "Snapdragon 4 Gen 1",
        "SM4450" to "Snapdragon 4 Gen 2",
        "SM4635" to "Snapdragon 4s Gen 2",
        "SM6115" to "Snapdragon 662",
        "SM6125" to "Snapdragon 665",
        "SM6350" to "Snapdragon 690",
        "SM6450" to "Snapdragon 6 Gen 1",
        "SM6475" to "Snapdragon 6 Gen 3",
        "SM7125" to "Snapdragon 720G",
        "SM7225" to "Snapdragon 750G",
        "SM7250" to "Snapdragon 765",
        "SM7325" to "Snapdragon 778G",
        "SM7350" to "Snapdragon 780G",
        "SM7435" to "Snapdragon 7s Gen 2",
        "SM7450" to "Snapdragon 7 Gen 1",
        "SM7475" to "Snapdragon 7+ Gen 2",
        "SM7550" to "Snapdragon 7 Gen 3",
        "SM7635" to "Snapdragon 7s Gen 3",
        "SM7675" to "Snapdragon 7+ Gen 3",
        "SM7750" to "Snapdragon 7 Gen 4",
        "SM8150" to "Snapdragon 855",
        "SM8250" to "Snapdragon 865",
        "SM8350" to "Snapdragon 888",
        "SM8450" to "Snapdragon 8 Gen 1",
        "SM8475" to "Snapdragon 8+ Gen 1",
        "SM8550" to "Snapdragon 8 Gen 2",
        "SM8635" to "Snapdragon 8s Gen 3",
        "SM8650" to "Snapdragon 8 Gen 3",
        "SM8735" to "Snapdragon 8s Gen 4",
        "SM8750" to "Snapdragon 8 Elite",
        "SM8845" to "Snapdragon 8 Gen 5",
        "SM8850" to "Snapdragon 8 Elite Gen 5",
        "MT6781" to "Helio G96",
        "MT6789" to "Helio G99",
        "MT6891" to "Dimensity 1100",
        "MT6895" to "Dimensity 8000",
        "MT6896" to "Dimensity 8200",
        "MT6897" to "Dimensity 8300",
        "MT6899" to "Dimensity 8400",
        "MT6983" to "Dimensity 9000",
        "MT6985" to "Dimensity 9200",
        "MT6989" to "Dimensity 9300",
        "MT6991" to "Dimensity 9400",
        "S5E8825" to "Exynos 1280",
        "S5E8835" to "Exynos 1380",
        "S5E8845" to "Exynos 1480",
        "S5E9925" to "Exynos 2200",
        "S5E9945" to "Exynos 2400",
    )

/** Editions with the same number, only their top speed in kHz gives them away. */
private val EDITIONS =
    mapOf(
        "SM7250" to listOf(2_700_000L to "Snapdragon 768G", 2_350_000L to "Snapdragon 765G"),
        "SM7325" to listOf(2_650_000L to "Snapdragon 782G", 2_480_000L to "Snapdragon 778G+"),
        "SM7635" to listOf(2_650_000L to "Snapdragon 7s Gen 4"),
        "SM8250" to listOf(3_150_000L to "Snapdragon 870", 3_000_000L to "Snapdragon 865+"),
        "SM8350" to listOf(2_950_000L to "Snapdragon 888+"),
        "MT6895" to listOf(2_800_000L to "Dimensity 8100"),
        "MT6983" to listOf(3_150_000L to "Dimensity 9000+"),
        "MT6985" to listOf(3_200_000L to "Dimensity 9200+"),
        "MT6989" to listOf(3_350_000L to "Dimensity 9300+"),
        "MT6991" to listOf(3_700_000L to "Dimensity 9400+"),
    )

/** Null for a number that stands for several chips which cannot be told apart. */
internal fun chipName(number: String, maxKhz: Long): String? {
    val chip = number.uppercase().substringBefore('-').substringBefore('/').take(7)
    return EDITIONS[chip]?.firstOrNull { (speed, _) -> maxKhz >= speed }?.second ?: CHIPS[chip]
}
