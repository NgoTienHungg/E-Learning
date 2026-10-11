package elearning.common.mapper;

public interface GenericMapper<E, R> {
    R toDto(E entity);

    default E toEntity(R dto) {
        return null;
    }
}
