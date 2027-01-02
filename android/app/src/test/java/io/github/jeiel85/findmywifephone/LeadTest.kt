package io.github.jeiel85.findmywifephone

import io.github.jeiel85.findmywifephone.data.LEAD_LENGTHS
import io.github.jeiel85.findmywifephone.ring.Lead
import io.github.jeiel85.findmywifephone.ring.LeadStep.FLASH
import io.github.jeiel85.findmywifephone.ring.LeadStep.QUIET
import io.github.jeiel85.findmywifephone.ring.LeadStep.VIBRATE
import io.github.jeiel85.findmywifephone.ui.leadWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 소리가 나기 전의 순서: 번쩍임 다음 진동, 그리고 거절할 시간 10초. */
class LeadTest {
    private fun lead(flash: Int, vibrate: Int) = Lead(flash, vibrate, least = 10)

    @Test fun wordsSayWhatReallyHappens() {
        assertEquals("번쩍임 5초 → 진동 5초 → 소리", leadWords(lead(5, 5)))
        assertEquals("번쩍임 20초 → 진동 10초 → 소리", leadWords(lead(20, 10)))
        assertEquals("짧으면 마지막 단계가 이어진다", "번쩍임 10초 → 소리", leadWords(lead(5, 0)))
        assertEquals("진동 10초 → 소리", leadWords(lead(0, 5)))
        assertEquals("조용히 10초 → 소리", leadWords(lead(0, 0)))
    }

    @Test fun everyChoiceLeavesTimeToDeclineAndMatchesItsWords() {
        for (f in LEAD_LENGTHS) for (v in LEAD_LENGTHS) {
            val l = lead(f, v)
            assertTrue("$f+$v", l.total >= 10)
            assertEquals("$f+$v", l.total, l.steps.sumOf { it.second })
            // 1초마다 실제로 하는 일이 설정에 적힌 순서·길이와 같다.
            val done = (l.total downTo 1).map(l::step)
            assertEquals("$f+$v", l.steps.flatMap { (step, sec) -> List(sec) { step } }, done)
            assertEquals("$f+$v", f > 0, FLASH in done)
            assertEquals("$f+$v", v > 0, VIBRATE in done)
            assertEquals("$f+$v", f + v == 0, QUIET in done)
            assertEquals("$f+$v", f + v in 1..9, l.stretched)
        }
    }

    @Test fun theTryOutIsShort() {
        assertEquals(6, Lead(3, 3, least = 0).total)
        assertEquals(0, Lead(0, 0, least = 0).total)
    }
}
