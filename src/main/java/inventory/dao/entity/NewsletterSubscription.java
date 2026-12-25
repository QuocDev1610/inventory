package inventory.dao.entity;

import javax.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "newsletter_subscription")
public class NewsletterSubscription {
    @Id
    @Column(length = 254)
    private String email;

    @Column(name = "subscribed_at", nullable = false)
    private Instant subscribedAt;
}
