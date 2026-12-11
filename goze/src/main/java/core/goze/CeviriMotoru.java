package core.goze;

/** Gerçek model (llama.cpp) bu arayüzün arkasına takılacak. */
public interface CeviriMotoru {
    interface Akis {
        /** false dönerse üretim durdurulur. */
        boolean parca(String metin);
    }

    boolean hazir();

    /** alternatif: rastgele örnekleme (her seferinde farklı); false: hep aynı, en olası çeviri. */
    void cevir(String metin, String hedefDil, boolean alternatif, Akis akis);
}
