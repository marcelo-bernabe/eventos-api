package cl.duoc.eventos.config;

import org.springframework.amqp.core.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Semana 8: colas de RabbitMQ (desplegado en un contenedor Docker).
 *  - Cola 1 (tickets.cola1): recibe los datos de cada operación sobre un ticket.
 *  - Cola 2 (tickets.cola2.errores): almacena los mensajes que fallaron al publicarse o procesarse.
 * La cola 1 tiene configurada la cola 2 como dead-letter: los mensajes rechazados o expirados también terminan ahí.
 */
@Configuration
public class RabbitConfig {

    public static final String RK_TICKET = "ticket";
    public static final String RK_ERROR = "error";

    @Bean
    DirectExchange ticketsExchange(@Value("${app.cola.exchange}") String exchange) {
        return new DirectExchange(exchange, true, false);
    }

    @Bean
    Queue cola1(@Value("${app.cola.cola1}") String nombre, @Value("${app.cola.exchange}") String exchange) {
        return QueueBuilder.durable(nombre)
                .deadLetterExchange(exchange)
                .deadLetterRoutingKey(RK_ERROR)
                .build();
    }

    @Bean
    Queue cola2(@Value("${app.cola.cola2}") String nombre) {
        return QueueBuilder.durable(nombre).build();
    }

    @Bean
    Binding bindingCola1(Queue cola1, DirectExchange ticketsExchange) {
        return BindingBuilder.bind(cola1).to(ticketsExchange).with(RK_TICKET);
    }

    @Bean
    Binding bindingCola2(Queue cola2, DirectExchange ticketsExchange) {
        return BindingBuilder.bind(cola2).to(ticketsExchange).with(RK_ERROR);
    }
}
