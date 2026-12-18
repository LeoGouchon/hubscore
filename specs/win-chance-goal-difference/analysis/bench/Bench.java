import java.util.Random;

// Rough cost of the goal-difference win chance in plain Java (synthetic data, 31 players).
public class Bench {
    static final int P = 31; static final double HL = 120, TAU = 7, SIG = 4;

    public static void main(String[] a) {
        for (int n : new int[]{1500, 6000}) {
            Random r = new Random(1); int[][] team = new int[n][4]; double[] day = new double[n], m = new double[n];
            for (int i = 0; i < n; i++) {
                boolean duo = r.nextBoolean(); int[] p = r.ints(0, P).distinct().limit(4).toArray();
                team[i] = duo ? p : new int[]{p[0], -1, p[1], -1}; day[i] = i * 0.4; m[i] = r.nextInt(19) - 9;
            }
            for (int w = 0; w < 3; w++) page(team, day, m, n);
            long t = System.nanoTime(); int reps = 20; for (int k = 0; k < reps; k++) page(team, day, m, n);
            double pageMs = (System.nanoTime() - t) / 1e6 / reps;
            t = System.nanoTime(); for (int i = 0; i < n; i++) predict(team, day, m, i); double fullMs = (System.nanoTime() - t) / 1e6;
            for (int w = 0; w < 3; w++) pass(team, day, m, n, n - 50);
            t = System.nanoTime(); for (int k = 0; k < reps; k++) pass(team, day, m, n, n - 50); double passMs = (System.nanoTime() - t) / 1e6 / reps;
            t = System.nanoTime(); pass(team, day, m, n, 0); double fullPassMs = (System.nanoTime() - t) / 1e6;
            System.out.printf("matches=%d | page of 50 from scratch: %.1f ms | every match from scratch: %.0f ms | page of 50 by one pass: %.1f ms | every match by one pass: %.0f ms%n", n, pageMs, fullMs, passMs, fullPassMs);
        }
    }

    static double sink;
    static void page(int[][] team, double[] day, double[] m, int n) { for (int i = n - 50; i < n; i++) sink += predict(team, day, m, i); }

    // one chronological pass, decayed sums, a solve only for the matches from index `from`
    static void pass(int[][] team, double[] day, double[] m, int n, int from) {
        double[][] s = new double[P][P]; double[] c = new double[P];
        for (int i = 0; i < n; i++) {
            if (i > 0) { double f = Math.pow(.5, (day[i] - day[i - 1]) / HL); for (int x = 0; x < P; x++) { c[x] *= f; for (int y = 0; y < P; y++) s[x][y] *= f; } }
            double[] zi = z(team[i]);
            if (i >= from) {
                double[][] a = new double[P][]; for (int x = 0; x < P; x++) { a[x] = s[x].clone(); a[x][x] += SIG * SIG / (TAU * TAU); }
                chol(a); double[] mu = solve(a, c), v = solve(a, zi); double mean = 0, var = 0;
                for (int k = 0; k < P; k++) { mean += zi[k] * mu[k]; var += zi[k] * v[k]; }
                sink += phi(mean / Math.sqrt(SIG * SIG + SIG * SIG * var));
            }
            for (int x : team[i]) if (x >= 0) { c[x] += zi[x] * m[i]; for (int y : team[i]) if (y >= 0) s[x][y] += zi[x] * zi[y]; }
        }
    }

    static double[] z(int[] t) {
        double[] z = new double[P]; double a = t[1] < 0 ? 1 : .5;
        z[t[0]] += a; if (t[1] >= 0) z[t[1]] += a; z[t[2]] -= a; if (t[3] >= 0) z[t[3]] -= a; return z;
    }

    // P(goal difference of match i > 0) from the matches strictly before it
    static double predict(int[][] team, double[] day, double[] m, int i) {
        double[][] s = new double[P][P]; double[] c = new double[P];
        for (int k = 0; k < P; k++) s[k][k] = SIG * SIG / (TAU * TAU);
        for (int j = 0; j < i && day[j] < day[i]; j++) {
            double w = Math.pow(.5, (day[i] - day[j]) / HL); double[] zj = z(team[j]);
            for (int x : team[j]) if (x >= 0) { c[x] += w * zj[x] * m[j]; for (int y : team[j]) if (y >= 0) s[x][y] += w * zj[x] * zj[y]; }
        }
        double[] zi = z(team[i]); chol(s); double[] mu = solve(s, c), v = solve(s, zi);
        double mean = 0, var = 0; for (int k = 0; k < P; k++) { mean += zi[k] * mu[k]; var += zi[k] * v[k]; }
        return phi(mean / Math.sqrt(SIG * SIG + SIG * SIG * var));
    }

    static void chol(double[][] a) {
        for (int j = 0; j < P; j++) {
            for (int k = 0; k < j; k++) a[j][j] -= a[j][k] * a[j][k];
            a[j][j] = Math.sqrt(a[j][j]);
            for (int i = j + 1; i < P; i++) { for (int k = 0; k < j; k++) a[i][j] -= a[i][k] * a[j][k]; a[i][j] /= a[j][j]; }
        }
    }

    static double[] solve(double[][] l, double[] b) {
        double[] y = b.clone();
        for (int i = 0; i < P; i++) { for (int k = 0; k < i; k++) y[i] -= l[i][k] * y[k]; y[i] /= l[i][i]; }
        for (int i = P - 1; i >= 0; i--) { for (int k = i + 1; k < P; k++) y[i] -= l[k][i] * y[k]; y[i] /= l[i][i]; }
        return y;
    }

    static double phi(double x) { // Abramowitz-Stegun 7.1.26 erf, error < 1.5e-7
        double t = 1 / (1 + .3275911 * Math.abs(x) / Math.sqrt(2)), e = 1 - t * (.254829592 + t * (-.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429)))) * Math.exp(-x * x / 2);
        return .5 * (1 + Math.signum(x) * e);
    }
}
