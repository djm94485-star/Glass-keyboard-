package com.glasskeys.keyboard

import java.util.Locale

/** Words that offer an emoji in the right-hand suggestion slot. */
object EmojiWords {
    private val table = """
😂 lol lmao haha hahaha hehe funny joke
🤣 rofl lmfao
😭 cry crying kanna sob
😢 sad upset dukkho
🗿 sigma moai
💀 dead skull ded
❤️ love heart valobasha bhalobasha
😍 crush beautiful gorgeous
😘 kiss muah umma
🥰 cute adore
😊 happy smile khushi
😁 grin
😅 awkward oops
😉 wink
😎 cool swag
🤔 think thinking hmm hmmm
🙄 whatever eyeroll
😒 annoyed bored
😡 angry rag mad
🤬 wtf
😱 omg shocked scared
😮 wow
😴 sleep sleepy ghum
🥱 tired yawn
🤒 sick fever jor
🤮 vomit yuck eww
🥵 hot gorom
🥶 cold freezing
🤯 mindblown crazy
🥳 party celebrate
🎂 birthday cake
🎉 congrats congratulations
🎁 gift present
🙏 please plz pray thanks thank dhonnobad sorry
👍 ok okay okey yes done good nice
👎 no bad dislike
👌 perfect
👏 clap bravo
👋 hi hello bye
🤝 deal handshake
💪 strong power gym
✌️ peace victory
🤞 luck
🫡 salute boss
🤡 clown
👻 ghost bhoot
👽 alien
🤖 robot bot
💩 poop shit
😈 devil evil
😇 angel innocent
🤫 quiet secret chup
🤐 zip
🤥 liar lie
🤓 nerd
🧐 sus
🥺 pls
😏 smirk
😬 yikes
🫠 melt
🤤 yummy tasty
😋 delicious
🔥 fire lit hype
✨ magic sparkle
⭐ star
💯 hundred real facts
💔 broken breakup
🌹 rose
🌸 flower ful
🌙 moon night chad
☀️ sun morning
🌧️ rain brishti
🌈 rainbow
🌊 sea
🐱 cat meow billi
🐶 dog puppy kutta
🐍 snake
🐐 goat
🦁 lion
🐯 tiger
🐵 monkey
🍕 pizza
🍔 burger
🍟 fries
🍜 noodles
🍚 rice bhat
🍗 chicken
🐟 fish mach
🥚 egg dim
🥭 mango aam
🍎 apple
🍌 banana kola
☕ coffee tea cha
🥤 drink
🍦 icecream
🍫 chocolate
📱 phone mobile
💻 laptop computer
📷 photo camera pic
🎵 music song gaan
🎮 game gaming
⚽ football goal
🏏 cricket
🏆 winner trophy win
💰 money taka
📚 book study
📝 exam
🏠 home house basha
🏫 school college
🏥 hospital
🚗 car
🚌 bus
✈️ flight travel
🚀 rocket
⏰ time alarm
💡 idea
✅ correct
❌ wrong
⚠️ warning
👀 look see
🧠 brain
👑 king queen
💎 diamond
💸 expensive
🕌 mosque
🌙 eid
🇧🇩 bangladesh
"""

    private val byWord: Map<String, String> by lazy {
        val out = HashMap<String, String>()
        table.trim().lines().forEach { line ->
            val parts = line.trim().split(" ")
            parts.drop(1).forEach { out.getOrPut(it) { parts[0] } }
        }
        out
    }

    private val all: Set<String> by lazy { byWord.values.toSet() }

    fun of(word: String): String? = byWord[word.lowercase(Locale.ROOT)]
    fun isEmoji(s: String) = s in all
}
