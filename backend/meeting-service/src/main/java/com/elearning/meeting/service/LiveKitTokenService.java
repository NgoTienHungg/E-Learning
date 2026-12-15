package com.elearning.meeting.service;

import io.livekit.server.AccessToken;
import io.livekit.server.CanPublish;
import io.livekit.server.CanPublishData;
import io.livekit.server.CanPublishSources;
import io.livekit.server.CanSubscribe;
import io.livekit.server.RoomAdmin;
import io.livekit.server.RoomJoin;
import io.livekit.server.RoomName;
import io.livekit.server.RoomRecord;
import livekit.LivekitModels;
import livekit.LivekitModels.TrackSource;
import io.livekit.server.RoomServiceClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import retrofit2.Call;
import retrofit2.Response;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class LiveKitTokenService {

    @Value("${livekit.api-key:}")
    private String apiKey;

    @Value("${livekit.api-secret:}")
    private String apiSecret;

    @Value("${livekit.server-url:}")
    private String liveKitUrl;

    public String createToken(String roomName, String userId, String displayName, boolean moderator) {
        if (apiKey == null || apiKey.isBlank() || apiSecret == null || apiSecret.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình thông tin xác thực LiveKit");
        }

        AccessToken token = new AccessToken(apiKey, apiSecret);
        token.setIdentity(userId);
        token.setName(displayName);
        token.setTtl(TimeUnit.HOURS.toMillis(4));
        token.addGrants(
                new RoomJoin(true),
                new RoomName(roomName),
                new CanSubscribe(true),
                new CanPublishData(true));
        if (moderator) {
            token.addGrants(new CanPublish(true));
            token.addGrants(new RoomAdmin(true), new RoomRecord(true));
        } else {
            token.addGrants(
                    new CanPublish(true),
                    new CanPublishSources(List.of("screen_share", "screen_share_audio")));
        }
        return token.toJwt();
    }

    public void setParticipantPermission(
            String roomName,
            String identity,
            boolean canPublishMicrophone,
            boolean canPublishCamera) {
        if (liveKitUrl == null || liveKitUrl.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình địa chỉ LiveKit");
        }

        LivekitModels.ParticipantPermission.Builder permission =
                LivekitModels.ParticipantPermission.newBuilder()
                        .setCanSubscribe(true)
                        .setCanPublishData(true)
                        .setCanPublish(true)
                        .addCanPublishSources(TrackSource.SCREEN_SHARE)
                        .addCanPublishSources(TrackSource.SCREEN_SHARE_AUDIO);
        if (canPublishMicrophone) {
            permission.addCanPublishSources(TrackSource.MICROPHONE);
        }
        if (canPublishCamera) {
            permission.addCanPublishSources(TrackSource.CAMERA);
        }

        try {
            RoomServiceClient client = RoomServiceClient.createClient(liveKitUrl, apiKey, apiSecret);
            executeRequired(
                    client.updateParticipant(roomName, identity, null, null, permission.build(), null),
                    "Không thể cập nhật quyền của người tham gia trên LiveKit");
            LivekitModels.ParticipantInfo participant = executeRequired(
                    client.getParticipant(roomName, identity),
                    "Không thể tải danh sách luồng media của người tham gia trên LiveKit");
            for (LivekitModels.TrackInfo track : participant.getTracksList()) {
                boolean revokeTrack =
                        (track.getSource() == TrackSource.MICROPHONE && !canPublishMicrophone)
                        || (track.getSource() == TrackSource.CAMERA && !canPublishCamera);
                if (revokeTrack) {
                    executeRequired(
                            client.mutePublishedTrack(roomName, identity, track.getSid(), true),
                            "Không thể tắt luồng media đã bị thu hồi quyền trên LiveKit");
                }
            }
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Không thể cập nhật quyền của người tham gia trên LiveKit",
                    exception);
        }
    }

    private <T> T executeRequired(Call<T> call, String failureMessage) throws IOException {
        Response<T> response = call.execute();
        if (!response.isSuccessful()) {
            HttpStatus status = response.code() == HttpStatus.NOT_FOUND.value()
                    ? HttpStatus.NOT_FOUND
                    : HttpStatus.BAD_GATEWAY;
            throw new ResponseStatusException(status, failureMessage);
        }
        T body = response.body();
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, failureMessage);
        }
        return body;
    }
}
