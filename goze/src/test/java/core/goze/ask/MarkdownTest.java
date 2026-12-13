package core.goze.ask;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Random;
import java.util.regex.Pattern;

public class MarkdownTest {
    /** The expressions the scanner replaced: same result, but quadratic on unclosed tags. */
    private static final Pattern ELEMENTS =
            Pattern.compile("(?i)<button\\b[^>]*>.*?</button>|<(?:input|button|img)\\b[^>]*/?>");
    private static final Pattern TAGS = Pattern.compile(
            "(?i)</?(?:a|b|i|u|em|strong|span|div|p|br|font|center|form|button)\\b[^>]*>");

    private static void check(String in, String out) {
        assertEquals(in, out, Markdown.withoutHtml(in));
    }

    @Test
    public void removesButtonsAndCommonTags() {
        check("no tags", "no tags");
        check("<button>Make a PDF</button>", "");
        check("before <BUTTON type=\"x\">Make</Button> after", "before  after");
        check("<button>never closed", "never closed");
        check("a <b>bold</b> word<br/>", "a bold word");
        check("<img src=\"x\"><input type=text>text", "text");
        check("<a href=\"https://example.org\">link</a>", "link");
    }

    @Test
    public void keepsOtherText() {
        for (String s : new String[]{"2 < 3 and 5 > 4", "<body>", "<buttons>", "<b", "</img>", "a <", "<>",
                "List<String>"}) {
            check(s, s);
        }
    }

    @Test
    public void matchesTheOldExpressions() {
        String[] parts = {"<b>", "</b>", "<button>", "</button>", "</BUTTON>", "<button", "<img ", "/>", ">", " ", "x",
                "<a href=x>", "</p>", "<input>", "<bx>", "</", "<br/>", "</img>"};
        Random r = new Random(7);
        for (int n = 0; n < 20000; n++) {
            StringBuilder b = new StringBuilder();
            for (int k = r.nextInt(9); k >= 0; k--) b.append(parts[r.nextInt(parts.length)]);
            String s = b.toString();
            // The mark keeps the neighbours of a removed element from joining into a new tag.
            String old = TAGS.matcher(ELEMENTS.matcher(s).replaceAll("\u0001")).replaceAll("").replace("\u0001", "");
            assertEquals(s, old, Markdown.withoutHtml(s));
        }
    }

    @Test(timeout = 5000)
    public void longBrokenLinesStayFast() {
        for (String part : new String[]{"<a", "<button", "<button>", "<x", "</button", "<img ", "<b>"}) {
            StringBuilder b = new StringBuilder();
            while (b.length() < 1_000_000) b.append(part);
            Markdown.withoutHtml(b.toString());
            Markdown.withoutHtml(b.append('>').toString());
        }
    }
}
