package elearning.common.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    @Builder.Default
    private int code = 200;

    private String message;

    private T data;

    @JsonProperty("metadata")
    @JsonAlias({"metaData", "metadata"})
    private MetaData metaData;

    public MetaData getMetadata() {
        return this.metaData;
    }

    public void setMetadata(MetaData metaData) {
        this.metaData = metaData;
    }
}
