package org.atypical.carabassa.storage.fs.component;

import com.fasterxml.jackson.databind.ObjectMapper;
import net.coobird.thumbnailator.Thumbnails;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;
import org.atypical.carabassa.core.component.storage.DatasetStorage;
import org.atypical.carabassa.core.component.util.LocalizedMessage;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.StoredItem;
import org.atypical.carabassa.core.model.StoredItemInfo;
import org.atypical.carabassa.core.model.StoredItemThumbnail;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.model.impl.StoredItemImpl;
import org.atypical.carabassa.core.model.impl.StoredItemInfoImpl;
import org.atypical.carabassa.core.model.impl.StoredItemThumbnailImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import jakarta.annotation.PostConstruct;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.ZonedDateTime;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * No operation leaves a photo half done: the photo is the last file that moves, so until then nothing is lost, and there
 * is nothing to undo. A photo is never deleted after an error, because it may be the only copy.
 */
@Component
public class DatasetFSStorage implements DatasetStorage {

    private static final Logger logger = LoggerFactory.getLogger(DatasetFSStorage.class);

    private static final String NO_REPO_DIR_MESSAGE_KEY = "core.storage.repo.no_dir";
    private static final String DATASET_EXISTS_MESSAGE_KEY = "core.storage.repo.dataset.exists";
    private static final String ITEM_NOT_EXISTS_MESSAGE_KEY = "core.storage.repo.item.not_exists";

    public static final String DATASET_DIR = "dataset";
    public static final String TRASH_DIR = "trash";
    private static final String ARCHIVED_DIR = "archived";
    private static final String NOT_ARCHIVED_DIR = "not_archived";
    private static final String DELETED_PREFIX = ".deleted-";

    private static final String THUMBNAIL_SUFFIX = "_thumb";
    private static final String JSON_EXT = ".json";

    // the thumbnails of the other formats are written as JPEG
    private static final Set<String> TRANSPARENT_FORMATS = Set.of("png", "gif");
    private static final int FFMPEG_TIMEOUT_SECONDS = 30;

    @Value("${carabassa.repodir}")
    private String repoDir;

    @Autowired
    private LocalizedMessage localizedMessage;

    private final ObjectMapper mapper = new ObjectMapper();

    @SuppressWarnings("PMD.UnusedPrivateMethod")
    @PostConstruct
    private void postConstruct() throws IOException {
        Assert.notNull(repoDir, localizedMessage.getText(NO_REPO_DIR_MESSAGE_KEY));
        if (!Files.exists(Paths.get(repoDir))) {
            Files.createDirectories(Paths.get(repoDir));
        }
        Path datasetsRoot = Paths.get(repoDir, DATASET_DIR);
        if (!Files.exists(datasetsRoot)) {
            Files.createDirectories(datasetsRoot);
        }
    }

    @Override
    public void create(Dataset dataset) throws IOException, EntityExistsException {
        String datasetName = dataset.getName();
        Path datasetPath = getDatasetPath(datasetName);
        if (!Files.exists(datasetPath)) {
            Files.createDirectories(datasetPath);
        } else {
            throw new EntityExistsException(localizedMessage.getText(DATASET_EXISTS_MESSAGE_KEY, datasetName));
        }
    }

    @Override
    public void addItem(IndexedItem item, Resource inputItem) throws IOException {
        Files.createDirectories(getArchivePath(item));

        Path jsonPath = getJsonPath(item);
        boolean newJson = !Files.exists(jsonPath);
        try {
            writeJson(item);
            // A file with this name is the same photo, because the name is its hash. The database does not have it, so
            // it was left there by an earlier error.
            Files.move(inputItem.getFile().toPath(), getItemPath(item), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            if (newJson) {
                deleteQuietly(jsonPath);
            }
            throw e;
        }
        // the thumbnail is made when it is asked for: it is slow, and the service has the dataset locked
    }

    @Override
    public StoredItem getItem(IndexedItem item) throws IOException, EntityNotFoundException {
        StoredItem storedItem = new StoredItemImpl();
        Path itemPath = getItemPath(item);
        if (!Files.exists(itemPath)) {
            throw new EntityNotFoundException(localizedMessage.getText(ITEM_NOT_EXISTS_MESSAGE_KEY, item.getId()));
        }
        storedItem.setResource(new FileSystemResource(itemPath));
        try {
            storedItem.setStoredItemInfo(readJson(item));
        } catch (FileNotFoundException e) {
            storedItem.setStoredItemInfo(null);
        }

        return storedItem;
    }

    @Override
    public StoredItemThumbnail getItemThumbnail(IndexedItem item) throws IOException, EntityNotFoundException {
        if (!Files.exists(getItemPath(item))) {
            throw new EntityNotFoundException(localizedMessage.getText(ITEM_NOT_EXISTS_MESSAGE_KEY, item.getId()));
        }

        Path thumbnailPath = getThumbnailPath(item);
        boolean written = Files.exists(thumbnailPath) && Files.size(thumbnailPath) > 0;
        byte[] contents = written ? Files.readAllBytes(thumbnailPath) : writeThumbnail(item);
        // the generic one is not written, so that a later version can make the real one
        return new StoredItemThumbnailImpl(getThumbnailFilename(item),
                contents == null ? GenericThumbnail.of(item.getType()) : contents);
    }

    @Override
    public void deleteAll() throws IOException {
        FileUtils.deleteDirectory(Paths.get(repoDir).toFile());
    }

    @Override
    public void delete(Dataset dataset) throws IOException {
        Path datasetPath = getDatasetPath(dataset);
        if (!Files.exists(datasetPath)) {
            return;
        }
        // renaming the folder either works or changes nothing, but deleting its files one by one can stop halfway
        Path deletedPath = datasetPath.resolveSibling(DELETED_PREFIX + dataset.getId());
        Files.move(datasetPath, deletedPath);
        try {
            FileUtils.deleteDirectory(deletedPath.toFile());
        } catch (IOException e) {
            logger.warn("Files of the deleted dataset {} left in {}", dataset.getName(), deletedPath, e);
        }
    }

    @Override
    public void deleteItem(IndexedItem item) throws IOException {
        Path trashPath = getTrashPath(item.getDataset());
        if (!Files.exists(trashPath)) {
            Files.createDirectories(trashPath);
        }

        moveIfExists(getThumbnailPath(item), trashPath.resolve(getThumbnailFilename(item)));
        moveIfExists(getJsonPath(item), trashPath.resolve(getJsonFilename(item)));
        moveIfExists(getItemPath(item), trashPath.resolve(getArchiveFilename(item)));
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            logger.warn("File {} not deleted", path, e);
        }
    }

    private void moveIfExists(Path source, Path target) throws IOException {
        if (Files.exists(source)) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private Path getTrashPath(Dataset dataset) {
        return Paths.get(repoDir, TRASH_DIR, dataset.getName());
    }

    @Override
    public void reindex(IndexedItem updatedItem, IndexedItem previousItem) throws IOException {
        Path previousItemPath = getItemPath(previousItem);
        Path updatedItemPath = getItemPath(updatedItem);

        if (!updatedItemPath.equals(previousItemPath)) {
            Resource itemResource = new FileSystemResource(previousItemPath);

            addItem(updatedItem, itemResource);
            // they are the new ones when only the extension of the photo has changed
            if (!getJsonPath(updatedItem).equals(getJsonPath(previousItem))) {
                deleteQuietly(getJsonPath(previousItem));
                deleteQuietly(getThumbnailPath(previousItem));
            }
        }
    }

    @Override
    public void update(String originalDatasetName, Dataset updatedDataset) throws IOException {
        if (!originalDatasetName.equals(updatedDataset.getName())) {
            Files.move(getDatasetPath(originalDatasetName), getDatasetPath(updatedDataset.getName()));
        }
    }

    /** A photo without thumbnail is still a valid photo, so this never fails: null means that it has none. */
    private byte[] writeThumbnail(IndexedItem item) {
        Path thumbnailPath = getThumbnailPath(item);
        try {
            byte[] contents = item.getType() == ItemType.VIDEO
                    ? createVideoThumbnail(getItemPath(item))
                    : createThumbnail(getItemPath(item), item.getFormat());
            Files.write(thumbnailPath, contents);
            return contents;
        } catch (IOException | RuntimeException | OutOfMemoryError e) { // a huge photo may not fit in memory
            logger.warn("No thumbnail for item {} ({}): {}", item.getId(), item.getFormat(), e.toString());
            deleteQuietly(thumbnailPath);
            return null;
        }
    }

    private byte[] createThumbnail(Path itemPath, String format) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Thumbnails.Builder<File> thumbnail = Thumbnails.of(itemPath.toFile()).size(200, 200).keepAspectRatio(true);
        if (!TRANSPARENT_FORMATS.contains(format.toLowerCase())) {
            thumbnail.outputFormat(StoredItemThumbnail.THUMBNAIL_FORMAT);
        }
        thumbnail.toOutputStream(baos);
        return baos.toByteArray();
    }

    private byte[] createVideoThumbnail(Path itemPath) throws IOException {
        byte[] contents = createVideoThumbnail(itemPath, "1");
        if (contents.length == 0) { // the video is shorter
            contents = createVideoThumbnail(itemPath, "0");
        }
        if (contents.length == 0) {
            throw new IOException("ffmpeg could not read any image");
        }
        return contents;
    }

    /** The image of a second of the video, or nothing if there is none. */
    private byte[] createVideoThumbnail(Path itemPath, String second) throws IOException {
        Path tempThumbnail = Files.createTempFile("vthumb", ".jpg");
        Process process = null;
        try {
            process = new ProcessBuilder(
                    "ffmpeg", "-y", "-i", itemPath.toString(),
                    "-ss", second, "-vframes", "1",
                    "-vf", "scale=200:200:force_original_aspect_ratio=decrease",
                    "-f", "image2",
                    tempThumbnail.toString())
                    // it stops and waits when nobody reads what it writes
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(FFMPEG_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IOException("ffmpeg has not finished in " + FFMPEG_TIMEOUT_SECONDS + " seconds");
            }
            return process.exitValue() == 0 ? Files.readAllBytes(tempThumbnail) : new byte[0];
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Video thumbnail generation interrupted", e);
        } finally {
            if (process != null) {
                process.destroyForcibly();
            }
            Files.deleteIfExists(tempThumbnail);
        }
    }

    private StoredItemInfo readJson(IndexedItem item) throws IOException {
        return mapper.readValue(getJsonPath(item).toFile(), StoredItemInfoImpl.class);
    }

    private void writeJson(IndexedItem item) throws IOException {
        mapper.writeValue(getJsonPath(item).toFile(), new StoredItemInfoImpl(item.getFilename()));
    }

    private Path getItemPath(IndexedItem item) {
        return getArchivePath(item).resolve(getArchiveFilename(item));
    }

    private Path getJsonPath(IndexedItem item) {
        return getArchivePath(item).resolve(getJsonFilename(item));
    }

    private Path getThumbnailPath(IndexedItem item) {
        return getArchivePath(item).resolve(getThumbnailFilename(item));
    }

    private String getArchiveFilename(IndexedItem item) {
        String extension = getArchiveExtension(item);
        return getArchiveBasename(item) + (StringUtils.isBlank(extension) ? "" : "." + extension.toLowerCase());
    }

    private String getThumbnailFilename(IndexedItem item) {
        return "." + getArchiveBasename(item) + THUMBNAIL_SUFFIX + "." + StoredItemThumbnail.THUMBNAIL_FORMAT;
    }

    private String getJsonFilename(IndexedItem item) {
        return getArchiveBasename(item) + JSON_EXT;
    }

    private String getArchiveBasename(IndexedItem item) {
        return item.getHash();
    }

    private String getArchiveExtension(IndexedItem item) {
        String extension = item.getFormat();
        if (extension == null) {
            extension = FilenameUtils.getExtension(item.getFilename());
        }
        return extension;
    }

    private Path getArchivePath(IndexedItem item) {
        if (item.isArchived()) {
            return getArchivedPath(item);
        } else {
            return getNotArchivedPath(item);
        }
    }

    private Path getNotArchivedPath(IndexedItem item) {
        return Paths.get(getDatasetPath(item.getDataset()).toString(), getTypeDir(item.getType()), NOT_ARCHIVED_DIR);
    }

    private Path getArchivedPath(IndexedItem item) {
        // always in UTC, although the searches use another time zone: the files already stored are in these folders
        ZonedDateTime archiveTime = item.getArchiveTimeAsZoned("UTC");
        return Paths.get(getDatasetPath(item.getDataset()).toString(), getTypeDir(item.getType()), ARCHIVED_DIR,
                String.valueOf(archiveTime.getYear()), String.format("%02d", archiveTime.getMonth().getValue()),
                String.format("%02d", archiveTime.getDayOfMonth()));
    }

    private Path getDatasetPath(Dataset dataset) {
        return getDatasetPath(dataset.getName());
    }

    private Path getDatasetPath(String datasetName) {
        return Paths.get(repoDir, DATASET_DIR, datasetName);
    }

    private String getTypeDir(ItemType type) {
        return type.normalized();
    }

}
