import br.unicamp.cst.core.entities.*;
// Bug A: depois de Mind.shutDown() a JVM nao termina: cada Codelet cria um java.util.Timer
// (thread nao-daemon) no construtor e stop() nunca o cancela.
public class ReproTimer {
    public static void main(String[] a) throws Exception {
        Mind mind = new Mind();
        MemoryObject mo = mind.createMemoryObject("M");
        Codelet c = new Codelet() {
            public void accessMemoryObjects() {}
            public void calculateActivation() {}
            public void proc() { mo.setI(System.nanoTime()); }
        };
        c.setTimeStep(10);
        mind.insertCodelet(c);
        Codelet idle = new Codelet() { // nunca inserido nem iniciado
            public void accessMemoryObjects() {}
            public void calculateActivation() {}
            public void proc() {}
        };
        mind.start();
        Thread.sleep(100);
        mind.shutDown();
        long timers = Thread.getAllStackTraces().keySet().stream().filter(t -> t.getName().startsWith("Timer-") && !t.isDaemon()).count();
        System.out.println("threads Timer nao-daemon vivas apos shutDown: " + timers + " (2 codelets criados, 1 nunca iniciado)");
        System.out.println("main terminou; se a JVM nao sair sozinha, o bug esta confirmado");
    }
}
