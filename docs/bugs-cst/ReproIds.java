import br.unicamp.cst.representation.idea.*;
import java.util.*;
import java.util.concurrent.*;
// Suspeita F: Idea.genId() faz lastId++ num campo estatico sem sincronizacao; Ideas criadas em
// threads paralelas (codelets diferentes) podem receber o mesmo id.
public class ReproIds {
    public static void main(String[] a) throws Exception {
        int threads = 4, each = 200000;
        ExecutorService ex = Executors.newFixedThreadPool(threads);
        List<Future<long[]>> fs = new ArrayList<>();
        for (int t = 0; t < threads; t++) fs.add(ex.submit(() -> { long[] ids = new long[each]; for (int i = 0; i < each; i++) ids[i] = new Idea("x").getId(); return ids; }));
        Set<Long> seen = new HashSet<>(); int dup = 0;
        for (Future<long[]> f : fs) for (long id : f.get()) if (!seen.add(id)) dup++;
        ex.shutdown();
        System.out.println(threads * each + " Ideas em " + threads + " threads: " + dup + " ids repetidos");
    }
}
