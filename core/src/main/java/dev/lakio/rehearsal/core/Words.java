package dev.lakio.rehearsal.core;

/** The words of a command line read as arguments: counts and numbers, each refusal its message. */
final class Words {

    private Words() {
    }

    static void expectWords(String[] w, int count, String message) {
        if (w.length != count) {
            throw new IllegalArgumentException(message);
        }
    }

    static double number(String word) {
        try {
            double d = Double.parseDouble(word);
            if (!Double.isFinite(d)) {
                throw new NumberFormatException();
            }
            return d;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a number: '" + word + "' (relative ~ and ^ are not accepted)");
        }
    }

    static double positive(String word) {
        double d = number(word);
        if (d <= 0) {
            throw new IllegalArgumentException("expected a number above 0: '" + word + "'");
        }
        return d;
    }
}
