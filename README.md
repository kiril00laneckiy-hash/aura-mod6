# Aura Mod 2 (Fabric 1.21.11)

Меню: Right Shift (можна змінити в Керуванні). Кнопки: KillAura, TargetStrafe, Range.

## Збірка .jar
1. Встанови JDK 21.
2. У цій папці виконай:  `gradle wrapper`  (один раз), потім  `./gradlew build`  (Windows: `gradlew.bat build`)
3. Готовий файл: `build/libs/aura-mod2-1.0.0.jar`
4. Поклади його в `.minecraft/mods` разом з Fabric Loader 0.18.x і Fabric API для 1.21.11.

Якщо Gradle каже, що якась версія не існує - онови її в gradle.properties.
