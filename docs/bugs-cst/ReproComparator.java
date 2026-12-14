import br.unicamp.cst.representation.idea.*;
import java.util.*;
// Bug C: IdeaComparator viola o contrato de Comparator para nomes com indice ([n]):
// compare(a,b) e compare(b,a) dao -1 quando os indices sao iguais, e compare(a,a) da -1.
public class ReproComparator {
    public static void main(String[] args) {
        IdeaComparator c = new IdeaComparator();
        Idea a = new Idea("x[0]", 1), b = new Idea("y[0]", 2);
        System.out.println("compare(x[0], y[0]) = " + c.compare(a, b) + ", compare(y[0], x[0]) = " + c.compare(b, a) + ", compare(x[0], x[0]) = " + c.compare(a, a));
        Random r = new Random(1);
        int failures = 0, trials = 2000;
        String msg = null;
        for (int t = 0; t < trials; t++) {
            List<Idea> l = new ArrayList<>();
            for (int i = 0; i < 64; i++) l.add(new Idea("e" + i + "[" + r.nextInt(8) + "]", i));
            try { Collections.sort(l, c); } catch (IllegalArgumentException e) { failures++; msg = e.getMessage(); }
        }
        System.out.println("Collections.sort com 64 Ideas e indices repetidos: " + failures + " de " + trials + " falharam" + (msg == null ? "" : " (" + msg + ")"));
        // pelo caminho de uso normal: Idea.add ordena a cada insercao
        failures = 0;
        for (int t = 0; t < 300; t++) {
            Idea root = new Idea("root");
            try { for (int i = 0; i < 64; i++) root.add(new Idea("e" + i + "[" + r.nextInt(8) + "]", i)); } catch (IllegalArgumentException e) { failures++; }
        }
        System.out.println("Idea.add de 64 filhos com indices repetidos: " + failures + " de 300 falharam");
    }
}
