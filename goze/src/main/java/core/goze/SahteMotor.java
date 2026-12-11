package core.goze;

/** Çeviri YAPMAZ; paylaşımı sınamak için metni kelime kelime geri yollar. */
public class SahteMotor implements CeviriMotoru {
    @Override
    public boolean hazir() {
        return false;
    }

    @Override
    public void cevir(String metin, String hedefDil, boolean alternatif, Akis akis) {
        if (!akis.parca("[deneme → " + hedefDil + "] ")) return;
        for (String kelime : metin.split("\\s+")) {
            try {
                Thread.sleep(80);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (!akis.parca(kelime + " ")) return;
        }
    }
}
