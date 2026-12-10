package io.github.michaelsibony.docassistant.llm;

/** Opérations sur les vecteurs d'embeddings. */
public final class Vectors {

    private Vectors() {
    }

    /** Ramène le vecteur à une norme de 1 ; un vecteur nul reste nul. */
    public static float[] normalize(double[] values) {
        double sum = 0;
        for (double v : values) {
            sum += v * v;
        }
        float[] result = new float[values.length];
        if (sum == 0) {
            return result;
        }
        double norm = Math.sqrt(sum);
        for (int i = 0; i < values.length; i++) {
            result[i] = (float) (values[i] / norm);
        }
        return result;
    }

    public static float[] normalize(float[] values) {
        double[] copy = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            copy[i] = values[i];
        }
        return normalize(copy);
    }

    /** Similarité cosinus de deux vecteurs normés : leur produit scalaire. */
    public static double cosine(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("Dimensions différentes : " + a.length + " et " + b.length);
        }
        double dot = 0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
        }
        return dot;
    }

    public static boolean isZero(float[] vector) {
        for (float v : vector) {
            if (v != 0f) {
                return false;
            }
        }
        return true;
    }

    /** Représentation littérale attendue par pgvector : {@code [0.1,0.2,...]}. */
    public static String toPgVector(float[] vector) {
        StringBuilder sb = new StringBuilder(vector.length * 10).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(vector[i]);
        }
        return sb.append(']').toString();
    }
}
