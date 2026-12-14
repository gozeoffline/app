package core.goze;

/** Does NOT translate; sends the text back word by word to test the connection. */
public class EchoEngine implements TranslationEngine {
    @Override
    public boolean isReady() {
        return false;
    }

    @Override
    public void translate(String text, String sourceLanguage, String targetLanguage, boolean alternative,
                          Output output) {
        if (!output.part("[test → " + targetLanguage + "] ")) return;
        for (String word : text.split("\\s+")) {
            try {
                Thread.sleep(80);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (!output.part(word + " ")) return;
        }
    }
}
