package demo.slice.contracts;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class MessageTypesTests {

    @Test
    void everyMessageHasAUniqueTypeName() {
        var classes = Stream.of(Command.class, Event.class)
                .flatMap(sealed -> Arrays.stream(sealed.getPermittedSubclasses()))
                .toList();

        var types = classes.stream().map(MessageTypes::typeOf).toList();

        assertThat(types).doesNotHaveDuplicates().hasSize(classes.size());
        assertThat(MessageTypes.idClassMapping()).hasSize(classes.size());
    }

    @Test
    void commandsAreNamedAfterTheirConsumer() {
        assertThat(MessageTypes.typeOf(Command.AuthorizePayment.class)).startsWith("payment.");
        assertThat(MessageTypes.typeOf(Command.PrepareOrder.class)).startsWith("kitchen.");
        assertThat(MessageTypes.typeOf(Command.DispatchDelivery.class)).startsWith("delivery.");
    }
}
