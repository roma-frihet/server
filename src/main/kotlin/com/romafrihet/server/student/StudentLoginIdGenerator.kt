package com.romafrihet.server.student

import org.springframework.stereotype.Component
import java.security.SecureRandom

/** 교사가 나눠 주고 학생이 직접 치는 아이디라 초등학생이 아는 영어 단어와 숫자 4자리로 만든다. */
@Component
class StudentLoginIdGenerator {
    private val random = SecureRandom()

    fun generate(): String = WORDS[random.nextInt(WORDS.size)] + "%04d".format(random.nextInt(NUMBER_BOUND))

    private companion object {
        const val NUMBER_BOUND = 10_000

        // 동물, 자연, 사물만 쓴다. 사람, 신체, 종교를 뜻하거나 놀림이나 비하로 읽힐 수 있는 단어는 넣지 않는다.
        val WORDS =
            """
            ant bee bird cat deer duck eagle fish fox frog hawk koala lamb lion otter owl panda parrot
            penguin rabbit robin seal sheep swan tiger turtle whale wolf zebra dolphin giraffe puppy kitten pony
            sky sun moon star cloud rain snow wind lake river sea hill rock sand leaf tree forest flower
            rose lily tulip grass seed wave island ocean spring summer autumn winter rainbow comet planet meadow valley
            apple grape lemon orange mango berry carrot corn potato tomato bread cake candy cookie honey
            book pen pencil paper desk chair lamp clock bell drum piano flute kite boat ship train
            bus bike car plane rocket map flag box bag cup spoon plate door window house bridge
            tower garden park ring key coin button ribbon basket blanket pillow mirror ladder wagon crayon puzzle
            """
                .trim()
                .split(Regex("\\s+"))
    }
}
