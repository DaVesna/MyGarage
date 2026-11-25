# Regole aggiuntive per R8. Le librerie portano già le proprie consumer rules.
# I nomi degli enum finiscono in database, DataStore e CSV: vanno conservati.
-keepclassmembers enum it.davide.mygarage.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
