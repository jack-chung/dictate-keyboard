/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class SelectiveCleanupTest : FunSpec({
    test("Han including supplementary characters or standalone I mean triggers cleanup") {
        listOf("講嘢", "𠀀", "I MEAN", "now, i   Mean it").forEach {
            SelectiveCleanup.needsCleanup(it) shouldBe true
        }
        listOf("", "Hello", "AI mean", "I meant", "I mean_time", "I mean2").forEach {
            SelectiveCleanup.needsCleanup(it) shouldBe false
        }
    }

    test("only accept the adjacent replacement and keep surrounding English intact") {
        val raw = "Meet Tuesday, I mean Wednesday at three."
        val corrected = "Meet Wednesday at three."
        SelectiveCleanup.validated(raw, corrected) shouldBe corrected
        listOf("", "Meet Wednesday.", "Meet Wednesday at four.", "Sure! $corrected").forEach {
            SelectiveCleanup.validated(raw, it) shouldBe raw
        }
    }

    test("accept contractions and adjacent Cantonese without dropping surrounding words") {
        SelectiveCleanup.validated("Let’s meet Tuesday, I mean Wednesday.", "Let’s meet Wednesday.") shouldBe
            "Let’s meet Wednesday."
        SelectiveCleanup.validated("星期二I mean星期三", "星期三") shouldBe "星期三"
    }

    test("keep explanatory, quoted and ambiguous speech") {
        listOf(
            "By reliable I mean predictable." to "By predictable.",
            "I mean it." to "It.",
            "Say “Tuesday, I mean Wednesday”." to "Say “Wednesday”.",
            "Send it, I mean now." to "Send now.",
            "Tuesday I mean Friday I mean Monday" to "Monday",
        ).forEach { (raw, edit) -> SelectiveCleanup.validated(raw, edit) shouldBe raw }
    }

    test("accept mixed correction and Hong Kong spelling with punctuation") {
        val raw = "我哋星期二 I mean 星期三先 deploy 呀"
        val corrected = "我哋星期三先 deploy 呀。"
        SelectiveCleanup.validated(raw, corrected) shouldBe corrected
        SelectiveCleanup.validated("今日开会呀", "今日開會呀。") shouldBe "今日開會呀。"
        SelectiveCleanup.validated("我哋今日开会呀", "我哋今日開會呀。") shouldBe "我哋今日開會呀。"
    }

    test("keep quantities, identifiers and Cantonese prohibitions intact") {
        listOf(
            "Set -5, I mean 6" to "Set -6",
            "Set 5, I mean -6" to "Set 6",
            "Use v1, I mean 2" to "Use v2",
            "要.5升" to "要5升",
            "你咪去呀" to "你要去呀",
            "你莫去" to "你要去",
        ).forEach { (raw, rewritten) -> SelectiveCleanup.validated(raw, rewritten) shouldBe raw }
    }

    test("preserve digits, polarity, technical terms and questions") {
        val raw = "你唔用 v1.2 咩"
        listOf("你要用 v1.2 咩", "你唔用 v12 咩", "你唔用 V1.2 咩", "係呀", "$raw？係呀").forEach {
            SelectiveCleanup.validated(raw, it) shouldBe raw
        }
    }
})
