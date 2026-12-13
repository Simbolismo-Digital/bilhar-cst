package br.unicamp.abwm.bilhar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import br.unicamp.cst.representation.idea.Idea;
import org.junit.jupiter.api.Test;

/**
 * Teste de fumaca da F0: confirma que o CST publicado em mavenLocal resolve e
 * que a classe Idea, base de tudo que vem depois, carrega e funciona.
 */
class AmbienteTest {

    @Test
    void cstResolveEIdeaFunciona() {
        Idea idea = new Idea("frame", 0);
        assertNotNull(idea);
        assertEquals("frame", idea.getName());
        assertEquals(0, idea.getValue());
    }
}
