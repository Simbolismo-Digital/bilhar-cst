import br.unicamp.cst.representation.idea.*;
// Bug E: toStringFull() (sem id) marca como laco (" #") qualquer no que imprima igual a um ja
// impresso, mesmo sendo outra Idea: irmaos com o mesmo nome e valor perdem os filhos na saida.
// Com toStringFull(true) o id entra no texto e a saida fica correta.
public class ReproPrint {
    public static void main(String[] a) {
        Idea root = new Idea("entities", "", 0);
        for (String name : new String[] {"e0", "e1"}) {
            Idea e = new Idea(name, "", 0);
            Idea pos = new Idea("position", "", 1);
            pos.add(new Idea("x", 10.0, 3)); pos.add(new Idea("y", 20.0, 3));
            e.add(pos);
            root.add(e);
        }
        System.out.println("=== toStringFull():\n" + root.toStringFull());
        System.out.println("=== toStringFull(true):\n" + root.toStringFull(true));
    }
}
