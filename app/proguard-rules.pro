# Regole R8 del progetto. Room, Compose e Play Services portano già le loro regole (consumer rules).

# osmdroid non ha regole proprie: carica alcune classi per riflessione (tile provider, archivi)
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
