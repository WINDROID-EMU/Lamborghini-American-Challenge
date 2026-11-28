<p align="center">
  <img src="docs/logo.png" alt="Lamborghini American Challenge" width="460">
</p>

# Lamborghini American Challenge — SNES Static Recompilation

Recompilação estática de **Lamborghini American Challenge (SNES)** baseada no framework **SNESRecomp**, com suporte nativo para **Linux Desktop** e **Android (`arm64-v8a`)**.

---

## Recursos

- **Modo Ultrawide 21:10 sem esticar:** renderização expandida diretamente na PPU (`404×192`, crop vertical de 192 linhas ativas para eliminar bordas pretas da versão PAL).
- **Versão Android (`arm64-v8a`):**
  - Tela de título dedicada em landscape tela cheia (edge-to-edge) com música de abertura.
  - Controles virtuais customizados (Direcional Esquerda/Direita, Acelerador, Nitro NOS, Start/Select) com opacidade ajustada e botão `PAD` para alternar visibilidade.
  - Navegação por toque e deslize nos menus.
- **RetroAchievements (`rcheevos`):**
  - Ícone de troféu na tela de título com login permanente.
  - Popup estilo **Xbox 360 Guide** com cantos arredondados e miniaturas oficiais das conquistas (desbloqueadas e restantes).
- **Editor Gráfico GUI (`tools/gfx_replacer_gui.py`):**
  - Substituição simples da tela de título (`boxart.tga`), visualização de camadas VRAM/CGRAM (Plano A, Plano B, Sprites) e exportação/injeção de tiles SNES 4bpp.

---

## Como Compilar (Android)

### Pré-requisitos
- Android SDK & NDK `26.3.11579264`
- CMake, Ninja, Java 17 e Gradle

### Passos
```bash
git clone --recursive https://github.com/WINDROID-EMU/Lamborghini-American-Challenge.git
cd Lamborghini-American-Challenge
git clone --depth 1 https://github.com/RetroAchievements/rcheevos.git external/rcheevos

cmake -S . -B build-android-arm64 -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_HOME/ndk/26.3.11579264/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-28 \
  -DCMAKE_BUILD_TYPE=Release
cmake --build build-android-arm64 --parallel

mkdir -p android/app/src/main/jniLibs/arm64-v8a
cp build-android-arm64/libmain.so android/app/src/main/jniLibs/arm64-v8a/libmain.so
gradle -p android assembleDebug
```

> **Nota:** Nenhuma ROM protegida por direitos autorais é distribuída neste repositório.
