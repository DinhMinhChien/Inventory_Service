package com.example.inventory_service.consumer;

import com.example.inventory_service.events.ProductCreatedEvent;
import com.example.inventory_service.service.InventoryService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ProductCreatedConsumer {

    private final InventoryService inventoryService;
    private final ObjectMapper objectMapper;

    /**
     * Lỗi tạm thời (DB, mạng...) -> retry 2s, 4s, 8s rồi vào DLT.
     * Lỗi không thể tự khỏi (JSON hỏng, dữ liệu sai) -> vào DLT ngay, không retry.
     */
    @RetryableTopic(
            attempts = "4",
            backoff = @Backoff(delay = 2000, multiplier = 2.0, maxDelay = 30000),
            exclude = {
                    JsonProcessingException.class,
                    IllegalArgumentException.class,
                    NullPointerException.class
            }
    )
    @KafkaListener(topics = "product-created")
    public void handleProductCreated(String rawJson) throws JsonProcessingException {
        ProductCreatedEvent event = objectMapper.readValue(rawJson, ProductCreatedEvent.class);
        inventoryService.initializeInventory(event);
    }

    @DltHandler
    public void handleDlt(String rawJson, @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        // Chỗ này nên đẩy cảnh báo (alert) hoặc lưu lại để xử lý tay
        log.error("product-created không xử lý được, topic={}, payload={}", topic, rawJson);
    }
}