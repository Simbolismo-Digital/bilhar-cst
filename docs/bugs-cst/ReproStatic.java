import br.unicamp.cst.representation.idea.*;
import java.util.*;
import java.util.concurrent.*;
// Bug D: toStringFull de Ideas DIFERENTES em threads paralelas sai errado, porque
// Idea guarda em campo estatico (listtoavoidloops) a lista usada para detectar lacos.
public class ReproStatic {
    static Idea make() {
        Idea f = new Idea("frame", 1);
        f.add(new Idea("index", 0)); f.add(new Idea("t", 0.5));
        Idea e = new Idea("entity", ""); e.add(new Idea("index", 0)); f.add(e);
        return f;
    }
    public static void main(String[] a) throws Exception {
        String expected = make().toStringFull();
        ConcurrentHashMap<String, Integer> wrong = new ConcurrentHashMap<>();
        ExecutorService ex = Executors.newFixedThreadPool(4);
        for (int w = 0; w < 4; w++) ex.submit(() -> {
            for (int i = 0; i < 20000; i++) { String s = make().toStringFull(); if (!s.equals(expected)) wrong.merge(s, 1, Integer::sum); }
        });
        ex.shutdown(); ex.awaitTermination(1, TimeUnit.MINUTES);
        int total = wrong.values().stream().mapToInt(Integer::intValue).sum();
        System.out.println("esperado (uma thread):\n" + expected);
        System.out.println("4 threads, 80000 chamadas: " + total + " saidas erradas");
        wrong.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(1)
            .forEach(e -> System.out.println("mais comum (" + e.getValue() + " vezes):\n" + e.getKey()));
        System.exit(0);
    }
}
