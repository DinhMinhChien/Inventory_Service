package com.example.inventory_service.consumer;

import com.example.inventory_service.events.ProductUpdatedEvent;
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
public class ProductUpdatedConsumer {

    private final InventoryService inventoryService;
    private final ObjectMapper objectMapper;

    /**
     * Retry 2s, 4s, 8s rồi vào DLT cho lỗi tạm thời, trong đó có InventoryItemNotReadyException
     * (event update đến trước khi product-created được xử lý).
     * Lỗi không thể tự khỏi (JSON hỏng, dữ liệu sai) -> vào DLT ngay.
     *
     * Lưu ý: InventoryItemNotReadyException phải extends RuntimeException trực tiếp,
     * không được extends IllegalArgumentException, nếu không nó bị loại khỏi retry.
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
    @KafkaListener(topics = "product-updated")
    public void handleProductUpdated(String rawJson) throws JsonProcessingException {
        ProductUpdatedEvent event = objectMapper.readValue(rawJson, ProductUpdatedEvent.class);
        inventoryService.updateInfoSnapshotProduct(event);
    }

    @DltHandler
    public void handleDlt(String rawJson, @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        // Event giá/counted bị mất ở đây nghĩa là snapshot trong inventory có thể lệch,
        // nên cần cảnh báo hoặc lưu lại để xử lý tay
        log.error("product-updated không xử lý được, topic={}, payload={}", topic, rawJson);
    }
}