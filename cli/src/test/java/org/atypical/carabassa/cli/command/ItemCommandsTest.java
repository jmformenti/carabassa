package org.atypical.carabassa.cli.command;

import org.atypical.carabassa.cli.dto.ItemToUpload;
import org.atypical.carabassa.cli.exception.ApiException;
import org.atypical.carabassa.cli.exception.ItemAlreadyExists;
import org.atypical.carabassa.cli.service.DatasetApiService;
import org.atypical.carabassa.restapi.representation.model.ItemRepresentation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;
import picocli.CommandLine;
import picocli.CommandLine.ExitCode;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class ItemCommandsTest {

    private final DatasetApiService api = mock(DatasetApiService.class);

    @TempDir
    private Path folder;

    private int run(Object command, String... args) {
        ReflectionTestUtils.setField(command, "datasetApiService", api);
        return new CommandLine(command).execute(args);
    }

    private List<ItemRepresentation> items(int n) {
        List<ItemRepresentation> list = new ArrayList<>();
        for (long i = 1; i <= n; i++) {
            ItemRepresentation item = mock(ItemRepresentation.class);
            when(item.getId()).thenReturn(i);
            list.add(item);
        }
        return list;
    }

    @Test
    void deleteWithoutSearchNorAllIsRejected() throws Exception {
        assertEquals(ExitCode.USAGE, run(new DeleteItemCommand(), "-d", "ds", "-f"));
        verify(api, never()).deleteItem(anyLong(), anyLong());
        verify(api, never()).findItems(anyLong());
    }

    @Test
    void deleteWithBlankSearchAndNoAllIsRejected() throws Exception {
        assertEquals(ExitCode.USAGE, run(new DeleteItemCommand(), "-d", "ds", "-s", "", "-f"));
        assertEquals(ExitCode.USAGE, run(new DeleteItemCommand(), "-d", "ds", "-s", " ", "-f"));
        verify(api, never()).deleteItem(anyLong(), anyLong());
        verify(api, never()).findItems(anyLong());
        verify(api, never()).findItems(anyLong(), anyString());
    }

    @Test
    void deleteAllWithForceDeletesEveryItemWithoutPrompt() throws Exception {
        when(api.findByName("ds")).thenReturn(1L);
        List<ItemRepresentation> list = items(250);
        when(api.findItems(1L)).thenReturn(list);
        InputStream in = System.in;
        System.setIn(new ByteArrayInputStream(new byte[0]));
        try {
            assertEquals(ExitCode.OK, run(new DeleteItemCommand(), "-d", "ds", "--all", "-f"));
        } finally {
            System.setIn(in);
        }
        verify(api, times(250)).deleteItem(anyLong(), anyLong());
    }

    @Test
    void deleteAllWithoutForceAndDeclinedConfirmationDeletesNothing() throws Exception {
        when(api.findByName("ds")).thenReturn(1L);
        List<ItemRepresentation> list = items(3);
        when(api.findItems(1L)).thenReturn(list);
        InputStream in = System.in;
        System.setIn(new ByteArrayInputStream("n\n".getBytes()));
        try {
            assertEquals(ExitCode.OK, run(new DeleteItemCommand(), "-d", "ds", "--all"));
        } finally {
            System.setIn(in);
        }
        verify(api, never()).deleteItem(anyLong(), anyLong());
    }

    @Test
    void deleteWithSearchUsesTheSearch() throws Exception {
        when(api.findByName("ds")).thenReturn(1L);
        List<ItemRepresentation> list = items(2);
        when(api.findItems(1L, "a=b")).thenReturn(list);
        assertEquals(ExitCode.OK, run(new DeleteItemCommand(), "-d", "ds", "-s", "a=b", "-f"));
        verify(api, times(2)).deleteItem(anyLong(), anyLong());
        verify(api, never()).findItems(1L);
    }

    @Test
    void reindexWithoutSearchReindexesAllItems() throws Exception {
        when(api.findByName("ds")).thenReturn(1L);
        List<ItemRepresentation> list = items(150);
        when(api.findItems(1L)).thenReturn(list);
        assertEquals(ExitCode.OK, run(new ReindexItemsCommand(), "-d", "ds"));
        verify(api, times(150)).reindex(anyLong(), anyLong());
    }

    @Test
    void itemThatFailsGivesSoftwareExitCodeButTheOthersAreDone() throws Exception {
        when(api.findByName("ds")).thenReturn(1L);
        List<ItemRepresentation> list = items(3);
        when(api.findItems(1L)).thenReturn(list);
        doThrow(new ApiException("boom")).when(api).deleteItem(1L, 2L);
        doThrow(new ApiException("boom")).when(api).reindex(1L, 2L);

        assertEquals(ExitCode.SOFTWARE, run(new DeleteItemCommand(), "-d", "ds", "--all", "-f"));
        assertEquals(ExitCode.SOFTWARE, run(new ReindexItemsCommand(), "-d", "ds"));

        verify(api, times(3)).deleteItem(anyLong(), anyLong());
        verify(api, times(3)).reindex(anyLong(), anyLong());
    }

    @Test
    void onlyYesConfirms(CapturedOutput output) throws Exception {
        when(api.findByName("ds")).thenReturn(1L);
        List<ItemRepresentation> list = items(1);
        when(api.findItems(1L)).thenReturn(list);

        // the last one is an input without anything
        for (String answer : List.of("\n", "no\n", "maybe\n", "yes, please\n", "")) {
            assertEquals(ExitCode.OK, runWithAnswer(answer, new DeleteItemCommand(), "-d", "ds", "--all"));
            assertEquals(ExitCode.OK, runWithAnswer(answer, new DeleteDatasetCommand(), "-d", "ds"));
        }
        verify(api, never()).deleteItem(anyLong(), anyLong());
        verify(api, never()).delete(anyLong());
        assertTrue(output.getOut().contains("[y|N]"));

        for (String answer : List.of("y\n", "Y\n", "yes\n", " YES \n", "y")) {
            assertEquals(ExitCode.OK, runWithAnswer(answer, new DeleteItemCommand(), "-d", "ds", "--all"));
        }
        verify(api, times(5)).deleteItem(1L, 1L);
    }

    @Test
    void uploadCountsEveryItemWithSeveralThreads(CapturedOutput output) throws Exception {
        final int THREADS = 8;
        final long MAX_WAIT_NANOS = 1_000_000;
        when(api.findByName("ds")).thenReturn(1L);
        AtomicInteger finished = new AtomicInteger();
        when(api.addItem(anyLong(), any())).thenAnswer(invocation -> {
            // the threads finish at the same time, so that they also count at the same time
            int lastOfTheGroup = (finished.getAndIncrement() / THREADS + 1) * THREADS;
            long limit = System.nanoTime() + MAX_WAIT_NANOS;
            while (finished.get() < lastOfTheGroup && System.nanoTime() < limit) {
                Thread.onSpinWait();
            }
            if (invocation.<ItemToUpload>getArgument(1).getFilename().startsWith("old")) {
                throw new ItemAlreadyExists("Item already exists.");
            }
            return 1L;
        });
        createFiles("new", 2_000);
        createFiles("old", 1_000);
        Files.writeString(folder.resolve("notes.txt"), "not a photo");

        assertEquals(ExitCode.OK, upload(THREADS));

        assertTrue(output.getOut().contains("Uploaded 2000 of 3000 items (1000 already existing, 0 error)"),
                () -> output.getOut().lines().filter(line -> line.contains("already existing,")).toList().toString());
        assertTrue(output.getOut().contains("( 3000 / 3000 )"));
    }

    @Test
    void uploadWithItemThatFailsGivesSoftwareExitCode(CapturedOutput output) throws Exception {
        when(api.findByName("ds")).thenReturn(1L);
        when(api.addItem(anyLong(), argThat(item -> item != null && item.getFilename().startsWith("bad"))))
                .thenThrow(new ApiException("boom"));
        createFiles("new", 2);
        createFiles("bad", 1);

        assertEquals(ExitCode.SOFTWARE, upload(1));

        assertTrue(output.getOut().contains("Uploaded 2 of 3 items (0 already existing, 1 error)"), output.getOut());
    }

    private int upload(int numThreads) {
        UploadDatasetCommand command = new UploadDatasetCommand();
        ReflectionTestUtils.setField(command, "numThreads", numThreads);
        return run(command, "-d", "ds", "-p", folder.toString());
    }

    private void createFiles(String prefix, int n) throws IOException {
        for (int i = 0; i < n; i++) {
            Files.createFile(folder.resolve(prefix + i + ".jpg"));
        }
    }

    private int runWithAnswer(String answer, Object command, String... args) {
        InputStream in = System.in;
        System.setIn(new ByteArrayInputStream(answer.getBytes()));
        try {
            return run(command, args);
        } finally {
            System.setIn(in);
        }
    }
}
