package org.atypical.carabassa.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.core.service.DatasetService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** With a database in a file, as in the application. The other tests have it in memory. */
public class DatabaseCloseIT {

    private static final Path APPLICATION_PROPERTIES = Path.of("src/main/resources/application.properties");

    @TempDir
    private Path repoDir;

    @Test
    public void closesTheDatabaseOfAnEarlierVersionWhenItStops() throws Exception {
        createDatabaseThatIsNeverClosed();

        try (ConfigurableApplicationContext application = start()) {
            application.getBean(DatasetService.class).create(new DatasetImpl("photos"));
            // the database is in this file, and the application has it open
            assertThrows(OverlappingFileLockException.class, this::lockDatabaseFile);
        }

        lockDatabaseFile();
        try (ConfigurableApplicationContext application = start()) {
            Dataset dataset = application.getBean(DatasetService.class).findByName("photos");
            assertEquals("photos", dataset.getName());
        }
    }

    /** H2 keeps DB_CLOSE_DELAY in the file, and the earlier versions of the application had -1. */
    private void createDatabaseThatIsNeverClosed() throws SQLException {
        String url = "jdbc:h2:" + repoDir.resolve("carabassa.db") + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.execute("SHUTDOWN");
        }
    }

    private ConfigurableApplicationContext start() throws IOException {
        return new SpringApplicationBuilder(Application.class).run(
                "--server.port=0",
                "--carabassa.repodir=" + repoDir,
                "--carabassa.tempdir=" + repoDir.resolve("tmp"),
                "--spring.jpa.hibernate.ddl-auto=update",
                "--spring.datasource.username=sa",
                "--spring.datasource.url=" + getApplicationUrl());
    }

    /** The tests have their own application.properties, so this reads the one of the application. */
    private String getApplicationUrl() throws IOException {
        Properties properties = new Properties();
        try (InputStream file = Files.newInputStream(APPLICATION_PROPERTIES)) {
            properties.load(file);
        }
        return properties.getProperty("spring.datasource.url");
    }

    /** H2 locks the file while the database is open. */
    private void lockDatabaseFile() throws IOException {
        try (FileChannel file = FileChannel.open(repoDir.resolve("carabassa.db.mv.db"), StandardOpenOption.WRITE);
                FileLock lock = file.tryLock()) {
            assertNotNull(lock);
        }
    }

}
