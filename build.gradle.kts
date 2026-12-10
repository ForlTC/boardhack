plugins {
    id("com.android.application") version "8.3.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.23" apply false
    // Python на Android для шашек (py-draughts через SimpleEngine); MIT,
    // 15.0.1 поддерживает AGP 8.1-8.5, целевой Python 3.11, minSdk 24+
    id("com.chaquo.python") version "15.0.1" apply false
}
