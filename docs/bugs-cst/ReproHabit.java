import br.unicamp.cst.core.entities.*;
import br.unicamp.cst.representation.idea.*;
// Bug B: HabitExecutionerCodelet continua executando um Habit que ja saiu da memoria de habits.
public class ReproHabit {
    static int runs = 0;
    public static void main(String[] a) {
        Mind mind = new Mind();
        MemoryObject habits = mind.createMemoryObject("testHabits");
        MemoryObject out = mind.createMemoryObject("out");
        Idea h = new Idea("H"); h.setValue((Habit) i -> { runs++; Idea r = new Idea("root", ""); r.add(new Idea("out", runs)); return r; }); h.setScope(2);
        habits.setI(h);
        HabitExecutionerCodelet hec = new HabitExecutionerCodelet("test");
        hec.addInput(habits); hec.addOutput(out);
        hec.accessMemoryObjects(); hec.proc();
        System.out.println("com o habit na memoria: execucoes=" + runs);
        habits.setI(new Idea("nada", 0));   // o habit sai da memoria
        hec.accessMemoryObjects(); hec.proc();
        hec.accessMemoryObjects(); hec.proc();
        System.out.println("depois de tirar o habit da memoria e rodar 2 ciclos: execucoes=" + runs + " (esperado 1)");
        System.exit(0);
    }
}
