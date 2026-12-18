package com.nnm.bot.admin.service.bot.command.impl;

import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateAssetDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateAssetImageDTO;
import com.nnm.bot.admin.repository.bot.command.BotTemplateThemeRepository;
import com.nnm.bot.admin.service.bot.command.BotTemplateAssetService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.storage.ObjectStorage;
import com.nnm.bot.common.storage.ObjectStorage.ObjectEntry;
import com.nnm.bot.common.storage.ObjectStorage.StoredObject;
import com.nnm.bot.common.storage.ObjectStorageException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.resource.constant.TemplateAssetConstants;
import jakarta.annotation.Resource;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

/** 用独立对象键持久化发布图像。读取不依赖命令上下文、主题改名或管理员会话。 */
@Service
public class BotTemplateAssetServiceImpl implements BotTemplateAssetService {
    private static final String OBJECT_PREFIX = "bot/template-assets/";
    private static final int MAX_IMAGE_BYTES = 256 * 1024;
    private static final int MAX_IMAGE_EDGE = 1024;
    private static final Map<String, String> SUPPORTED_FORMATS =
        Map.of("png", MediaType.IMAGE_PNG_VALUE, "jpeg", MediaType.IMAGE_JPEG_VALUE);

    private static final String WEBP = "image/webp";
    private static final Set<String> UPLOAD_TYPES = Set.copyOf(SUPPORTED_FORMATS.values());

    /** 管理操作校验主题存在，公开图片直接通过稳定对象键读取。 */
    @Resource
    private BotTemplateThemeRepository botTemplateThemeRepository;
    /** 现有私有对象存储，仅通过专用前缀承载模板素材。 */
    @Resource
    private ObjectStorage objectStorage;
    /** {@inheritDoc} 检查并重新编码位图后，才写入可被读取的对象键。 */
    @Override
    public BotTemplateAssetDTO publish(long themeId, InputStream source, long size) throws IOException {
        BusinessAssert.isTrue(size > 0 && size <= MAX_IMAGE_BYTES, BotManagementErrorCode.TEMPLATE_ASSET_SIZE_INVALID);
        requireTheme(themeId);
        byte[] upload = source.readNBytes(MAX_IMAGE_BYTES + 1);
        BusinessAssert.isTrue(upload.length == size, BotManagementErrorCode.TEMPLATE_ASSET_SIZE_INVALID);
        EncodedImage image = encode(upload);
        UUID assetId = UUID.randomUUID();
        try (InputStream bytes = new ByteArrayInputStream(image.bytes())) {
            objectStorage.put(objectId(themeId, assetId), bytes, image.bytes().length, image.contentType());
        }
        return asset(themeId, assetId, image.bytes().length);
    }

    /** {@inheritDoc} 直接读取原有对象目录，使此前已上传的素材也能回显。 */
    @Override
    public List<BotTemplateAssetDTO> list(long themeId) {
        requireTheme(themeId);
        String prefix = themePrefix(themeId);
        return objectStorage.listDirectory(prefix).stream()
            .filter(object -> object.id().startsWith(prefix) && object.size() > 0 && object.size() <= MAX_IMAGE_BYTES)
            .filter(object -> TemplateAssetConstants.PUBLIC_ASSET_ID.matcher(assetId(object, prefix)).matches())
            .sorted(Comparator.comparing(ObjectEntry::modifiedAt).reversed().thenComparing(ObjectEntry::id))
            .map(object -> asset(themeId, UUID.fromString(assetId(object, prefix)), object.size()))
            .toList();
    }

    /** {@inheritDoc} 只在当前主题的目录内定位对象，主题 URI 不可作为任意对象键。 */
    @Override
    public void delete(long themeId, UUID assetId) {
        requireTheme(themeId);
        objectStorage.delete(objectId(themeId, assetId));
    }

    /** {@inheritDoc} 只读取本命名空间内符合上传约束的对象，并在返回前释放存储连接。 */
    @Override
    public Optional<BotTemplateAssetImageDTO> image(long themeId, UUID assetId) throws IOException {
        if (themeId < 1) {
            return Optional.empty();
        }
        return readImage(objectId(themeId, assetId), UPLOAD_TYPES);
    }

    /** {@inheritDoc} 版本参与对象键，模板修改或回滚都不会串用另一个版本的像素。 */
    @Override
    public Optional<BotTemplateAssetImageDTO> builtIn(String fileName, String version) throws IOException {
        if (!TemplateAssetConstants.BUILT_IN_ASSET_FILE.matcher(fileName).matches()
            || version == null || !version.matches(TemplateAssetConstants.ASSET_VERSION))
            return Optional.empty();
        String objectId = OBJECT_PREFIX + "built-in/" + version + "/" + fileName;
        String contentType = fileName.endsWith(".png") ? MediaType.IMAGE_PNG_VALUE : WEBP;
        return readImage(objectId, Set.of(contentType))
            .filter(image -> version.equals(versionOf(image.bytes())));
    }

    /** 与离线发布脚本使用同一 SHA-256 前六字节。 */
    private static String versionOf(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes), 0, 6);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("当前环境不支持 SHA-256", failure);
        }
    }

    /** 只读取大小和类型都满足对应发布方式的位图，不开放任意对象下载。 */
    private Optional<BotTemplateAssetImageDTO> readImage(String objectId, Set<String> allowedTypes) throws IOException {
        Optional<StoredObject> stored = objectStorage.stat(objectId)
            .filter(object -> object.size() > 0 && object.size() <= MAX_IMAGE_BYTES
                && object.contentType() != null && allowedTypes.contains(object.contentType()));
        if (stored.isEmpty()) {
            return Optional.empty();
        }
        StoredObject image = stored.get();
        try (InputStream input = objectStorage.open(objectId)) {
            byte[] bytes = input.readNBytes(MAX_IMAGE_BYTES + 1);
            if (bytes.length != image.size()) {
                return Optional.empty();
            }
            return Optional.of(new BotTemplateAssetImageDTO(image.contentType(), bytes));
        } catch (ObjectStorageException failure) {
            // 删除可能发生在读取元数据与打开对象之间。
            if (objectStorage.stat(objectId).isEmpty())
                return Optional.empty();
            throw failure;
        }
    }

    /** 只接受 JPEG、PNG，解码前限尺寸，重编码去掉上传文件携带的元数据和尾部内容。 */
    private static EncodedImage encode(byte[] bytes) {
        try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            BusinessAssert.isTrue(readers.hasNext(), BotManagementErrorCode.TEMPLATE_ASSET_FORMAT_INVALID);
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                String contentType = SUPPORTED_FORMATS.get(format);
                BusinessAssert.isTrue(contentType != null, BotManagementErrorCode.TEMPLATE_ASSET_FORMAT_INVALID);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                BusinessAssert.isTrue(width > 0 && height > 0 && width <= MAX_IMAGE_EDGE && height <= MAX_IMAGE_EDGE,
                    BotManagementErrorCode.TEMPLATE_ASSET_DIMENSIONS_INVALID);
                BufferedImage image = reader.read(0);
                ByteArrayOutputStream encoded = new ByteArrayOutputStream(bytes.length);
                try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(encoded)) {
                    BusinessAssert.isTrue(ImageIO.write(image, format, output),
                        BotManagementErrorCode.TEMPLATE_ASSET_FORMAT_INVALID);
                }
                BusinessAssert.isTrue(encoded.size() > 0 && encoded.size() <= MAX_IMAGE_BYTES,
                    BotManagementErrorCode.TEMPLATE_ASSET_SIZE_INVALID);
                return new EncodedImage(contentType, encoded.toByteArray());
            } finally {
                reader.dispose();
            }
        } catch (IOException malformed) {
            throw new BusinessException(BotManagementErrorCode.TEMPLATE_ASSET_FORMAT_INVALID, malformed);
        }
    }

    /** 把已校验的主题标识和不可枚举的 UUID 限定在模板对象前缀。 */
    private static String objectId(long themeId, UUID assetId) {
        return themePrefix(themeId) + assetId;
    }

    /** 返回带目录分隔符的主题对象前缀。 */
    private static String themePrefix(long themeId) {
        return OBJECT_PREFIX + themeId + "/";
    }

    /** 读取目录项中位于主题前缀之后的资产标识。 */
    private static String assetId(ObjectEntry object, String prefix) {
        return object.id().substring(prefix.length());
    }

    /** 上传和列表遵循同一套素材引用格式。 */
    private static BotTemplateAssetDTO asset(long themeId, UUID assetId, long size) {
        return new BotTemplateAssetDTO(assetId, TemplateAssetConstants.assetUri(themeId, assetId), size);
    }

    /** 限定上传、枚举和删除只能操作存在的主题。 */
    private void requireTheme(long themeId) {
        BusinessAssert.isTrue(themeId > 0 && botTemplateThemeRepository.existsById(themeId),
            BotManagementErrorCode.TEMPLATE_THEME_NOT_FOUND);
    }

    /** 编码完成的小型位图及输出类型。 */
    private record EncodedImage(String contentType, byte[] bytes) {}
}
