package inventory.dao;

import inventory.dao.entity.NewsletterSubscription;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NewsletterRepository extends Repository<NewsletterSubscription, String> {
    @Transactional
    @Modifying
    @Query(value = "insert into newsletter_subscription (email, subscribed_at) values (:email, CURRENT_TIMESTAMP) "
            + "on duplicate key update email = :email", nativeQuery = true)
    void subscribe(@Param("email") String email);

    long count();
}
