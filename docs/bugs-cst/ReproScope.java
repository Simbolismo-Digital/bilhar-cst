import br.unicamp.cst.representation.idea.*;
// Suspeita G: Idea implementa Category e Habit, e guessScope da escopo 2 (lei) a todo valor que
// seja Category ou Habit; um Link (Idea cujo valor e outra Idea) sai como lei.
public class ReproScope {
    public static void main(String[] a) {
        Idea entity = new Idea("e1", "", 0);
        Idea link = new Idea("agent", entity, 2);
        Idea property = new Idea("color", "red", 1);
        System.out.println("Link: tipo=" + link.getType() + " escopo=" + link.getScope() + " isHabit=" + link.isHabit());
        System.out.println("Property: tipo=" + property.getType() + " escopo=" + property.getScope());
        System.out.println("Idea instanceof Habit: " + (entity instanceof Habit) + ", instanceof Category: " + (entity instanceof Category));
    }
}
