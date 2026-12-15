package com.vccorp.eap.agent;

import com.vccorp.eap.agent.dto.AgentRequest;
import com.vccorp.eap.agent.dto.AgentResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkerAgentTmpVersioningTest {

    @TempDir
    Path tempDir;

    private static class TestDummyWorkerAgent implements WorkerAgent {
        @Override
        public String getAgentType() {
            return "planner";
        }

        @Override
        public AgentResult execute(AgentRequest request) {
            return new AgentResult(request.taskId(), getAgentType(), true, "content", "PASS", null);
        }
    }

    @Test
    @DisplayName("TC-TEST-04: WorkerAgent tự tăng phiên bản tệp nháp v1, v2, v3 không ghi đè")
    void testAutoIncrementTmpVersioning() throws IOException {
        WorkerAgent agent = new TestDummyWorkerAgent();

        int v1 = agent.writeTmpFile(tempDir, "Bản nháp lần 1");
        assertEquals(1, v1);
        Path file1 = tempDir.resolve("planner-tmp-v1.md");
        assertTrue(Files.exists(file1));
        assertEquals("Bản nháp lần 1", Files.readString(file1));

        int v2 = agent.writeTmpFile(tempDir, "Bản nháp lần 2 đã sửa");
        assertEquals(2, v2);
        Path file2 = tempDir.resolve("planner-tmp-v2.md");
        assertTrue(Files.exists(file2));
        assertEquals("Bản nháp lần 2 đã sửa", Files.readString(file2));
        // Kiểm tra file v1 vẫn nguyên vẹn không bị ghi đè
        assertEquals("Bản nháp lần 1", Files.readString(file1));

        int v3 = agent.writeTmpFile(tempDir, "Bản nháp lần 3 hoàn thiện");
        assertEquals(3, v3);
        Path file3 = tempDir.resolve("planner-tmp-v3.md");
        assertTrue(Files.exists(file3));
        assertEquals("Bản nháp lần 3 hoàn thiện", Files.readString(file3));
    }
}
