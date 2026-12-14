package com.elearning.media.service;

import com.elearning.media.entity.MediaFile;
import com.elearning.media.enums.FileStatus;
import com.elearning.media.kafka.dto.VideoProcessedEvent;
import com.elearning.media.kafka.producer.VideoProcessedProducer;
import com.elearning.media.repository.MediaFileRepository;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class HlsTranscodeServiceTest {

    private MediaFileRepository stubRepository(MediaFile foundFile) {
        return (MediaFileRepository) Proxy.newProxyInstance(
                MediaFileRepository.class.getClassLoader(),
                new Class<?>[]{MediaFileRepository.class},
                (proxy, method, args) -> {
                    if ("findById".equals(method.getName())) {
                        return Optional.ofNullable(foundFile);
                    }
                    throw new UnsupportedOperationException("Unexpected repository call: " + method.getName());
                }
        );
    }

    @Test
    void transcodeToHls_skipsWhenAlreadyReadyAndRepublishesEventWithLessonId() {
        MediaFile readyFile = MediaFile.builder()
                .id("media-1")
                .fileName("raw-videos/test.mp4")
                .bucket("elearning")
                .status(FileStatus.READY)
                .hlsMasterPath("lesson/hls/media-1/master.m3u8")
                .build();

        List<VideoProcessedEvent> publishedEvents = new ArrayList<>();
        VideoProcessedProducer stubProducer = new VideoProcessedProducer(null, null) {
            @Override
            public void sendProcessedEvent(VideoProcessedEvent event) {
                publishedEvents.add(event);
            }
        };

        HlsTranscodeService service = new HlsTranscodeService(
                null,
                stubRepository(readyFile),
                stubProducer
        );

        service.transcodeToHls("media-1", "lesson-1", "user-1");

        assertEquals(1, publishedEvents.size());
        VideoProcessedEvent event = publishedEvents.get(0);
        assertEquals("media-1", event.getMediaId());
        assertEquals("lesson-1", event.getLessonId());
        assertEquals("READY", event.getStatus());
        assertEquals("lesson/hls/media-1/master.m3u8", event.getHlsMasterPath());
    }

    @Test
    void transcodeToHls_skipsWhenAlreadyReadyWithoutLessonIdAndDoesNotPublishEvent() {
        MediaFile readyFile = MediaFile.builder()
                .id("media-2")
                .fileName("raw-videos/test2.mp4")
                .bucket("elearning")
                .status(FileStatus.READY)
                .hlsMasterPath("lesson/hls/media-2/master.m3u8")
                .build();

        List<VideoProcessedEvent> publishedEvents = new ArrayList<>();
        VideoProcessedProducer stubProducer = new VideoProcessedProducer(null, null) {
            @Override
            public void sendProcessedEvent(VideoProcessedEvent event) {
                publishedEvents.add(event);
            }
        };

        HlsTranscodeService service = new HlsTranscodeService(
                null,
                stubRepository(readyFile),
                stubProducer
        );

        service.transcodeToHls("media-2", null, "user-1");

        assertTrue(publishedEvents.isEmpty());
    }

    @Test
    void buildHlsCommand_usesStreamCopyForH264Aac() {
        List<String> cmd = HlsTranscodeService.buildHlsCommand(
                "ffmpeg",
                Path.of("/tmp/input.mp4"),
                Path.of("/tmp/hls_output"),
                true,
                true,
                3
        );

        String joined = String.join(" ", cmd);
        assertTrue(joined.contains("-c:v copy"));
        assertTrue(joined.contains("-c:a copy"));
        assertTrue(joined.contains("-hls_flags independent_segments"));
        assertFalse(joined.contains("libx264"));
    }

    @Test
    void buildHlsCommand_usesBoundedThreadsForVideoReencodeAndCopiesAacAudio() {
        List<String> cmd = HlsTranscodeService.buildHlsCommand(
                "ffmpeg",
                Path.of("/tmp/input.mp4"),
                Path.of("/tmp/hls_output"),
                false,
                true,
                3
        );

        String joined = String.join(" ", cmd);
        assertTrue(joined.contains("-c:v libx264"));
        assertTrue(joined.contains("-threads 3"));
        assertTrue(joined.contains("-c:a copy"));
    }

    @Test
    void buildHlsCommand_reencodesBothVideoAndAudioWhenIncompatible() {
        List<String> cmd = HlsTranscodeService.buildHlsCommand(
                "ffmpeg",
                Path.of("/tmp/input.webm"),
                Path.of("/tmp/hls_output"),
                false,
                false,
                3
        );

        String joined = String.join(" ", cmd);
        assertTrue(joined.contains("-c:v libx264"));
        assertTrue(joined.contains("-threads 3"));
        assertTrue(joined.contains("-c:a aac"));
        assertTrue(joined.contains("-b:a 128k"));
    }
}
