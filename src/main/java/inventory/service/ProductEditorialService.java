package inventory.service;

import inventory.model.ShopProductView;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.stereotype.Service;

import java.util.*;

/** Nội dung theo mã hàng được ưu tiên trước các bài viết dùng chung cho một dòng máy. */
@Service
public class ProductEditorialService {

    public static class EditorialTable {
        private final String caption;
        private final List<String> headers;
        private final List<List<String>> rows;

        public EditorialTable(String caption, List<String> headers, List<List<String>> rows) {
            this.caption = caption;
            this.headers = headers;
            this.rows = rows;
        }

        public String getCaption() { return caption; }
        public List<String> getHeaders() { return headers; }
        public List<List<String>> getRows() { return rows; }
    }

    public static class EditorialFaq {
        private final String question;
        private final String answer;

        public EditorialFaq(String question, String answer) {
            this.question = question;
            this.answer = answer;
        }

        public String getQuestion() { return question; }
        public String getAnswer() { return answer; }
    }

    public static class EditorialSection {
        private final String anchorId;
        private final String heading;
        private final List<String> paragraphs;
        private final List<String> bullets;
        private final String callout;
        private final String imageUrl;
        private final String imageCaption;
        private final EditorialTable table;

        public EditorialSection(String anchorId,
                                String heading,
                                List<String> paragraphs,
                                List<String> bullets,
                                String callout,
                                String imageUrl,
                                String imageCaption,
                                EditorialTable table) {
            this.anchorId = anchorId;
            this.heading = heading;
            this.paragraphs = paragraphs != null ? paragraphs : Collections.emptyList();
            this.bullets = bullets != null ? bullets : Collections.emptyList();
            this.callout = callout;
            this.imageUrl = imageUrl;
            this.imageCaption = imageCaption;
            this.table = table;
        }

        public String getAnchorId() { return anchorId; }
        public String getHeading() { return heading; }
        public List<String> getParagraphs() { return paragraphs; }
        public List<String> getBullets() { return bullets; }
        public String getCallout() { return callout; }
        public String getImageUrl() { return imageUrl; }
        public String getImageCaption() { return imageCaption; }
        public EditorialTable getTable() { return table; }
    }

    public static class EditorialArticle {
        private final String badge;
        private final String headline;
        private final String intro;
        private final List<String> keyHighlights;
        private final List<EditorialSection> sections;
        private final List<EditorialFaq> faqs;
        private final String closingNote;

        public EditorialArticle(String badge,
                                String headline,
                                String intro,
                                List<String> keyHighlights,
                                List<EditorialSection> sections,
                                List<EditorialFaq> faqs,
                                String closingNote) {
            this.badge = badge;
            this.headline = headline;
            this.intro = intro;
            this.keyHighlights = keyHighlights != null ? keyHighlights : Collections.emptyList();
            this.sections = sections != null ? sections : Collections.emptyList();
            this.faqs = faqs != null ? faqs : Collections.emptyList();
            this.closingNote = closingNote;
        }

        public String getBadge() { return badge; }
        public String getHeadline() { return headline; }
        public String getIntro() { return intro; }
        public List<String> getKeyHighlights() { return keyHighlights; }
        public List<EditorialSection> getSections() { return sections; }
        public List<EditorialFaq> getFaqs() { return faqs; }
        public String getClosingNote() { return closingNote; }
    }

    private final Map<String, EditorialArticle> catalog = loadCatalog();
    private final Map<String, List<Closeup>> closeups = loadCloseups();

    public static class Closeup {
        public String label, title, image, crop;

        public Closeup() {}

        private Closeup(String image, int index) {
            this.image = image;
            this.label = "Chi tiết";
            this.title = "Góc nhìn " + index;
            this.crop = "full";
        }
    }

    private static Map<String, List<Closeup>> loadCloseups() {
        try (InputStream in = new ClassPathResource("product-closeups.json").getInputStream()) {
            return new ObjectMapper().readValue(in, new TypeReference<Map<String, List<Closeup>>>() {});
        } catch (IOException ex) {
            throw new IllegalStateException("Không đọc được product-closeups.json", ex);
        }
    }

    public List<Closeup> closeupsFor(ShopProductView view) {
        if (view == null || view.getProduct() == null) return List.of();
        String sku = Objects.toString(view.getProduct().getCode(), "").trim().toUpperCase(Locale.ROOT);
        List<Closeup> selected = closeups.get(sku);
        if (selected != null) return selected;

        // Mã mới dùng tối đa hai ảnh phụ do cửa hàng cung cấp.
        List<String> images = view.getAllImages();
        List<Closeup> fallback = new ArrayList<>();
        for (int i = 1; i < images.size() && i <= 2; i++) {
            fallback.add(new Closeup(images.get(i), i));
        }
        return fallback;
    }

    private static class Story {
        public String title, intro, question, answer;
        public List<String> highlights;
        public List<Feature> sections;
    }

    private static class Feature {
        public String heading, body, image, caption;
    }

    private static Map<String, EditorialArticle> loadCatalog() {
        Map<String, EditorialArticle> articles = new HashMap<>();
        try (InputStream in = new ClassPathResource("catalog-stories.json").getInputStream()) {
            Map<String, Story> stories = new ObjectMapper().readValue(in, new TypeReference<Map<String, Story>>() {});
            stories.forEach((sku, story) -> {
                List<EditorialSection> sections = new ArrayList<>();
                for (Feature feature : story.sections) {
                    sections.add(new EditorialSection("feature-" + sections.size(), feature.heading,
                            List.of(feature.body), null, null, feature.image, feature.caption, null));
                }
                articles.put(sku, new EditorialArticle("Khám phá sản phẩm", story.title, story.intro,
                        story.highlights, List.copyOf(sections), List.of(new EditorialFaq(story.question, story.answer)), null));
            });
            return Map.copyOf(articles);
        } catch (IOException ex) {
            throw new IllegalStateException("Không đọc được catalog-stories.json", ex);
        }
    }

    public EditorialArticle resolveFor(ShopProductView view) {
        if (view == null || view.getProduct() == null) {
            return null;
        }
        String name = view.getProduct().getName() != null ? view.getProduct().getName().toLowerCase(Locale.ROOT) : "";
        String code = view.getProduct().getCode() != null ? view.getProduct().getCode().toLowerCase(Locale.ROOT) : "";
        EditorialArticle article = catalog.get(code.trim().toUpperCase(Locale.ROOT));
        if (article != null) return article;
        String cat = view.getCategoryName() != null ? view.getCategoryName().toLowerCase(Locale.ROOT) : "";

        // Exclude accessories even if name mentions "cho iPhone 16/17/18"
        if (cat.contains("phụ kiện") || name.contains("ốp") || name.contains("sạc")
                || name.contains("cáp") || name.contains("combo") || name.contains("cường lực")) {
            return null;
        }

        if (name.contains("18 pro max") || code.startsWith("ip18pm")) {
            return buildIphone18ProMax();
        }
        if (name.contains("17 pro max") || code.startsWith("ip17pm")) {
            return buildIphone17ProMax();
        }
        if (name.contains("16 pro max") || code.startsWith("ip16pm")) {
            return buildIphone16Pro(true);
        }
        if ((name.contains("16 pro") && !name.contains("max")) || (code.startsWith("ip16p") && !code.startsWith("ip16pm"))) {
            return buildIphone16Pro(false);
        }
        if (name.contains("iphone duo") || name.contains("duo fold") || code.startsWith("ipduo")) {
            return buildIphoneDuo();
        }
        if (name.contains("macbook pro 16 m5")) {
            return buildMacBookAirProM5();
        }
        return null;
    }

    private EditorialArticle buildIphone18ProMax() {
        List<String> highlights = Arrays.asList(
                "Camera 48MP Pro Fusion khẩu độ cơ học 4 mức (ƒ/1,48 – ƒ/4,0) + Tele zoom quang 4x/8x & Selfie 18MP Center Stage",
                "Chip Apple A20 Pro hiệu năng đỉnh cao đi cùng hệ thống tản nhiệt buồng hơi thế hệ mới",
                "Pin xem video liên tục lên đến 43 giờ – màn hình 6,9 inch ProMotion 120Hz sáng 3.000 nit",
                "Dynamic Island thu gọn hỗ trợ hiển thị đồng thời 3 Hoạt Động Trực Tiếp & Apple Intelligence tiếng Việt trên iOS 27"
        );

        EditorialTable apertureTable = new EditorialTable(
                "Hướng dẫn chọn 4 mức khẩu độ cơ học trên camera chính 48MP Pro Fusion",
                Arrays.asList("Mức khẩu độ", "Nên dùng khi chụp", "Lưu ý nhỏ khi bấm máy"),
                Arrays.asList(
                        Arrays.asList("ƒ/1,48", "Chụp đêm, quán cà phê hoặc phòng thiếu sáng", "Vùng nét mỏng, nên chạm lấy nét đúng chủ thể chính"),
                        Arrays.asList("ƒ/1,8", "Chụp chân dung hằng ngày, xóa phông quang học", "Cân bằng lượng sáng thu vào và độ nét viền chủ thể"),
                        Arrays.asList("ƒ/2,8", "Chụp nhóm 2-4 người đứng hơi lệch hàng", "Mở rộng vùng nét tốt hơn ƒ/1,8, tùy khoảng cách và ánh sáng"),
                        Arrays.asList("ƒ/4,0", "Chụp tập thể nhiều hàng, phong cảnh, đèn đường", "Vùng nét sâu nhất trong 4 mức, cần giữ chắc tay khi trời tối")
                )
        );

        List<EditorialSection> sections = Arrays.asList(
                new EditorialSection(
                        "ip18-design",
                        "Thiết kế khung nhôm nguyên khối, 4 màu sắc mới và chuẩn kháng nước IP68",
                        Arrays.asList(
                                "Thiết kế cạnh viền phẳng kết hợp khung nhôm nguyên khối giúp iPhone 18 Pro Max cầm chắc tay và tản nhiệt đều hơn. Mặt trước trang bị Ceramic Shield 2, mặt lưng dùng Ceramic Shield, đi kèm chuẩn kháng nước, bụi IP68 (chịu độ sâu 6 mét trong 30 phút ở điều kiện thử nghiệm). Máy nặng 249g, cho cảm giác đầm tay; cụm camera sau nhô cao khiến máy hơi kênh nhẹ nếu đặt trên mặt phẳng không dùng ốp.",
                                "Điểm nhấn ngoại hình thế hệ iPhone 18 series nằm ở bảng màu gồm Đen, Bạc, Băng Thanh và Đỏ Burgundy. Trong 4 màu này, chỉ Bạc có mặt trên thế hệ trước, còn Đỏ Burgundy là sắc màu hoàn toàn mới:"
                        ),
                        Arrays.asList(
                                "Đen: Đơn giản, lịch sự, hợp môi trường công sở và dễ phối mọi loại ốp lưng.",
                                "Bạc: Tông sáng, sạch, ít lộ dấu vân tay hơn các tông màu tối.",
                                "Băng Thanh: Tông xanh nhạt thanh lịch, mới mẻ nhưng không quá phô trương.",
                                "Đỏ Burgundy: Tông đỏ rượu vang trầm sang trọng, nổi bật và dễ nhận diện ngay thế hệ iPhone 18."
                        ),
                        "Ghi nhận thực tế: Khung nhôm tản nhiệt mát hơn hẳn khung Titan đời 16 Pro Max (mặt lưng ấm đều, không tụ nhiệt quanh cụm camera) nhưng mềm hơn nếu va đập mạnh. Khi dán kính cường lực và gắn ốp chống sốc, tổng trọng lượng đạt khoảng 280g – 300g, bạn nên đeo ốp mỏng nhẹ để cầm một tay thoải mái hơn.",
                        "/assets/img/products/iphone-18-pro-max-1.jpg",
                        "iPhone 18 Pro Max với khung nhôm nguyên khối tinh xảo và bảng màu Đỏ Burgundy ấn tượng",
                        null
                ),
                new EditorialSection(
                        "ip18-display",
                        "Dynamic Island gọn hơn, hiển thị 3 Hoạt Động Trực Tiếp trên màn hình 6,9 inch",
                        Arrays.asList(
                                "iPhone 18 Pro Max sở hữu màn hình OLED Super Retina XDR 6,9 inch, độ phân giải 2.868 × 1.320 pixel, mật độ điểm ảnh 460 ppi và tần số quét ProMotion 120Hz. Màn hình hỗ trợ Always-On, HDR, True Tone, dải màu rộng P3 và Haptic Touch, mang lại hình ảnh sắc nét, màu sắc sống động và chuyển động mượt mà.",
                                "Độ sáng ngoài trời tối đa 3.000 nit kết hợp lớp phủ chống phản chiếu giúp quan sát dễ dàng dưới nắng gắt, trong khi độ sáng tối thiểu 1 nit bảo vệ mắt khi đọc ban đêm. Lớp phủ kháng dầu hạn chế tối đa bám vân tay.",
                                "Đáng chú ý, Dynamic Island được thu gọn tinh tế và hỗ trợ hiển thị đồng thời tối đa 3 Hoạt Động Trực Tiếp – giúp bạn theo dõi cuốc xe công nghệ, nhạc đang phát và bộ đếm giờ cùng lúc mà không cần chuyển ứng dụng."
                        ),
                        null,
                        null,
                        "/assets/img/products/iphone-18-pro-max-2.jpg",
                        "Màn hình Super Retina XDR 6,9 inch 3.000 nit cùng Dynamic Island thế hệ mới",
                        null
                ),
                new EditorialSection(
                        "ip18-camera",
                        "Camera chính 48MP khẩu độ thay đổi 4 mức, tele zoom 4x/8x và selfie 18MP",
                        Arrays.asList(
                                "Cụm camera 48MP Pro Fusion gồm 3 ống kính: camera chính 48MP Fusion Main (24 mm) tích hợp chống rung quang học dịch chuyển cảm biến thế hệ 2; camera Ultra Wide 48MP (13 mm, ƒ/2,2) hỗ trợ góc siêu rộng và macro; và camera Telephoto 48MP (100 mm). Điểm đột phá cốt lõi là ống kính chính có khẩu độ thay đổi cơ học 4 mức (ƒ/1,48 – ƒ/1,8 – ƒ/2,8 – ƒ/4,0) dùng 6 lá khẩu cắt laser.",
                                "Khác với xóa phông bằng thuật toán, khi mở khẩu lớn, hiệu ứng bokeh được tạo trực tiếp bằng quang học ống kính. Người dùng phổ thông chỉ cần để chế độ Auto: máy tự khép khẩu về ƒ/2,8 – ƒ/4,0 khi chụp nhóm/tài liệu và tự mở ƒ/1,48 khi thiếu sáng.",
                                "Camera Telephoto 48MP hỗ trợ zoom quang học 4x (100 mm) và zoom chất lượng quang học 8x (200 mm, ảnh 12MP), phạm vi zoom chất lượng quang học 16x (0,5x–8x) và zoom số đến 40x. Camera trước 18MP Center Stage (ƒ/1,9) tự động mở rộng khung hình khi có thêm người bước vào, cực tiện cho selfie nhóm hoặc gọi video gia đình."
                        ),
                        null,
                        "Kinh nghiệm chụp thực tế: Ảnh từ camera chính có màu sắc trung tính và giàu chi tiết; mức zoom 8x sắc nét vào ban ngày, còn buổi tối nên ưu tiên tiêu cự 4x gốc để ảnh trong trẻo và ít nhiễu hạt hơn.",
                        "/assets/img/products/iphone-18-pro-max-3.jpg",
                        "Hệ thống 3 camera 48MP Pro Fusion với 6 lá khẩu cơ học cắt laser đột phá",
                        apertureTable
                ),
                new EditorialSection(
                        "ip18-pro-controls",
                        "Điều khiển Pro, Phong Cách Nhiếp Ảnh 3 và Hình Ảnh Tham Chiếu của Apple",
                        Arrays.asList(
                                "Với người thích làm chủ khung hình chuyên sâu, iPhone 18 Pro Max bổ sung Điều khiển Pro ngay trong ứng dụng Camera, cho phép chỉnh tay khẩu độ, tốc độ màn trập, cân bằng trắng và theo dõi biểu đồ histogram trực tiếp để phơi sáng vệt đèn xe hoặc kiểm soát vùng cháy sáng.",
                                "Máy nâng cấp lên Phong Cách Nhiếp Ảnh 3 (Photographic Styles 3), cho phép tinh chỉnh sâu kết cấu và hiệu ứng hạt để tạo chất ảnh phim ngay trong máy. Ngoài ra, tính năng Hình Ảnh Tham Chiếu của Apple (Apple Reference Image) ghi lại dữ liệu cảm biến đã ký số xác thực lúc bấm chụp và lưu bản tham chiếu bất biến – tương tự con dấu xác thực ảnh gốc chưa qua chỉnh sửa AI, cực hữu ích cho phóng viên, giám định viên và môi giới bất động sản."
                        ),
                        null,
                        null,
                        "/assets/img/products/iphone-18-pro-max-4.jpg",
                        "Chip A20 Pro, tản nhiệt buồng hơi và thời lượng pin kỷ lục lên tới 43 giờ xem video",
                        null
                )
        );

        return new EditorialArticle(
                "Sản phẩm minh họa · Thông tin từ danh mục cửa hàng",
                "iPhone 18 Pro Max có gì mới? Những nâng cấp đáng chú ý",
                "iPhone 18 Pro Max mang đến loạt nâng cấp toàn diện về camera, hiệu năng và pin: camera Pro Fusion 48MP khẩu độ cơ học 4 mức, chip A20 Pro, tản nhiệt buồng hơi mới, pin 43 giờ xem video cùng màn hình 6,9 inch ProMotion 120Hz và Apple Intelligence tiếng Việt trên iOS 27 – giải quyết trọn vẹn nhu cầu chụp ảnh đa bối cảnh, quay phim hậu kỳ, chơi game nặng và xử lý AI ngay trên thiết bị.",
                highlights,
                sections,
                Collections.emptyList(),
                "Đặt mua iPhone 18 Pro Max chính hãng VN/A tại NovaApple Store để nhận ưu đãi Tết Bính Ngọ 2026, trả góp 0% và bảo hành 1 đổi 1 chuẩn Apple."
        );
    }

    // Không ghi giá hoặc dung lượng cố định vào bài dùng chung cho nhiều phiên bản.
    private EditorialArticle buildIphone16Pro(boolean max) {
        String model = max ? "iPhone 16 Pro Max" : "iPhone 16 Pro";
        String diagonal = max ? "6,9 inch" : "6,3 inch";
        List<EditorialSection> sections = List.of(
                new EditorialSection("ip16-screen", max ? "Thêm khoảng trống khi dựng video" : "Gọn hơn khi chụp bằng một tay",
                        List.of(max
                                ? "Khi cắt một đoạn phim, màn hình rộng giúp bạn quan sát khung hình phía trên và kéo mốc thời gian phía dưới. Nếu hay xem bản đồ hoặc đọc tài liệu, bạn cũng có thêm chỗ để tăng cỡ chữ."
                                : "Thân máy rộng 71,5 mm giúp bạn dễ giữ điện thoại khi chụp dọc. Nút Điều khiển Camera nằm ở cạnh bên, cho phép mở máy ảnh và chụp ngay khi bắt gặp một khoảnh khắc đẹp."),
                        null, null, max ? "/assets/img/catalog/iphone-16-pro-max-detail-1.jpg" : "/assets/img/catalog/iphone-16-pro-detail-1.webp",
                        "Màn hình Super Retina XDR " + diagonal + " của " + model + ".", null),
                new EditorialSection("ip16-camera", "Từ ảnh cả nhóm đến cận cảnh sân khấu",
                        List.of("Ống kính góc siêu rộng giúp lấy đủ cả nhóm khi bạn không thể lùi thêm. Ở buổi biểu diễn ngoài trời, hãy chuyển sang tele 5x để đưa chủ thể ở xa vào gần hơn mà vẫn giữ nguyên vị trí chụp."),
                        null, null, max ? "/assets/img/products/iphone-16-pro-max-3.jpg" : "/assets/img/products/iphone-16-pro-2.jpg",
                        "Cụm camera sau trên " + model + ".", null));
        return new EditorialArticle("Khám phá sản phẩm",
                model + (max ? " • Không gian rộng để xem và chỉnh ảnh" : " • Camera tele 5x trong thân máy gọn"),
                max ? "Màn hình 6,9 inch phù hợp với người thường xem phim và chỉnh video ngay trên điện thoại."
                    : "Bản Pro có cùng tầm zoom quang học 5x như Pro Max trong một thân máy nhỏ hơn.",
                List.of("Màn hình " + diagonal + " với ProMotion đến 120 Hz", "Chip A18 Pro và khung titan", "Camera Fusion 48 MP và tele 5x"),
                sections, List.of(new EditorialFaq("Nên chọn dung lượng nào?",
                        "Mở Cài đặt → Cài đặt chung → Dung lượng iPhone trên máy cũ để kiểm tra số GB đã dùng. Nếu thường quay 4K hoặc tải phim để xem ngoại tuyến, hãy dành thêm chỗ cho các tệp đó. Giá sẽ thay đổi khi bạn chọn dung lượng ở đầu trang.")), null);
    }

    private EditorialArticle buildIphoneDuo() {
        List<String> highlights = Arrays.asList(
                "Màn hình gập bên trong 7,6 inch hỗ trợ Split View mở 2 ứng dụng song song cực mượt",
                "Khung hợp kim Titan Cấp 5 bóng gương & bản lề vi phun cát – 2 màu Trời Đêm & Trắng Ánh Sao",
                "Camera Fusion Main 48MP quay 4K Dolby Vision 120fps, camera FaceTime ẩn dưới màn hình liền mạch",
                "Ưu đãi đặc quyền NovaApple Store đến 5 triệu, trả góp 0% 18 tháng & BuyBack cam kết thu lại tối thiểu 65%"
        );

        List<EditorialSection> sections = Arrays.asList(
                new EditorialSection(
                        "duo-who",
                        "iPhone Duo 256GB phù hợp với ai?",
                        Arrays.asList(
                                "Với dung lượng 256GB, iPhone Duo hướng đến người dùng có nhu cầu lưu trữ vừa phải nhưng muốn tận hưởng trọn vẹn trải nghiệm đặc trưng của dòng iPhone gập đầu tiên từ Apple:"
                        ),
                        Arrays.asList(
                                "Người muốn trải nghiệm iPhone gập mới của Apple: Ưu tiên thiết kế gập độc bản, màn hình lớn và khả năng đa nhiệm cao.",
                                "Người có nhu cầu lưu trữ vừa phải: 256GB đủ cài ứng dụng, lưu ảnh, tài liệu và video quay hằng ngày.",
                                "Người thường xuyên dùng iCloud: Đồng bộ ảnh, video và tài liệu lên đám mây giúp giảm áp lực bộ nhớ trong.",
                                "Người làm việc & giải trí trên màn hình lớn: Màn hình trong 7,6 inch hỗ trợ Split View mở hai ứng dụng song song mượt mà.",
                                "Người muốn tối ưu chi phí: Bản 256GB có giá dễ tiếp cận nhất trong 4 phiên bản, thấp hơn bản 512GB 6,5 triệu đồng."
                        ),
                        "Lưu ý chọn dung lượng: Nếu bạn thường xuyên quay video 4K khung hình cao, lưu nhiều phim/tài liệu ngoại tuyến hoặc dự định dùng máy nhiều năm, hãy cân nhắc bản 512GB trở lên vì iPhone Duo không hỗ trợ khe thẻ nhớ.",
                        "/assets/img/products/iphone-duo-1.jpg",
                        "iPhone Duo mở rộng không gian hiển thị 7,6 inch cùng đa nhiệm Split View đẳng cấp",
                        null
                ),
                new EditorialSection(
                        "duo-storage",
                        "iPhone Duo 256GB có đủ dùng không? 3 điều cần biết trước khi chọn",
                        Arrays.asList(
                                "Với các nhu cầu phổ biến như liên lạc, mạng xã hội, công việc văn phòng, chụp ảnh và quay video hằng ngày, 256GB là mức dung lượng đủ dùng – nhất là khi kết hợp iCloud. Trước khi mua, bạn nên lưu ý 3 điểm sau:",
                                "• Dung lượng khả dụng thực tế thấp hơn 256GB: Cấu hình tiêu chuẩn (iOS 27 và các ứng dụng mặc định có thể xóa ~4,5GB) chiếm khoảng 12GB đến 24GB. Các mô hình Apple Intelligence trên thiết bị dùng thêm khoảng 7GB (có thể gỡ nếu tắt tính năng).",
                                "• Những gì chiếm nhiều bộ nhớ nhất: Camera Fusion Main chụp ảnh 48MP và quay video 4K Dolby Vision đến 120 fps tạo ra tệp dung lượng lớn (mặc định máy chụp 24MP cân bằng đẹp & gọn, quay HEVC/H.264). Lưu ý iPhone Duo không hỗ trợ ProRes và Apple Log 2 như dòng 18 Pro.",
                                "• Mẹo kiểm tra nhanh & chép dữ liệu siêu tốc: Trên iPhone cũ, vào Cài đặt > Cài đặt chung > Dung lượng iPhone để ước lượng nhu cầu. Cổng USB-C của iPhone Duo hỗ trợ chuẩn USB 3 tốc độ đến 10Gb/s (dùng cáp USB 3), giúp sao chép video lớn ra máy tính cực nhanh."
                        ),
                        null,
                        null,
                        "/assets/img/products/iphone-duo-2.jpg",
                        "Khung Titan Cấp 5 bóng gương, bản lề vi phun cát tinh xảo và cổng USB-C chuẩn USB 3 10Gb/s",
                        null
                ),
                new EditorialSection(
                        "duo-offer",
                        "Mua iPhone Duo 256GB tại NovaApple Store – Ưu đãi đặc quyền đến 5 triệu",
                        Arrays.asList(
                                "NovaApple Store là hệ thống phân phối sản phẩm Apple chính hãng VN/A uy tín. Khi đặt trước và sở hữu iPhone Duo 256GB tại NovaApple Store, quý khách nhận ngay trọn bộ đặc quyền:"
                        ),
                        Arrays.asList(
                                "Tổng gói ưu đãi lên đến 5 triệu đồng cùng chương trình trả góp 0% lãi suất kỳ hạn đến 18 tháng.",
                                "Thu cũ lên đời: Trợ giá thu cũ đổi mới trực tiếp lên đến 5 triệu đồng.",
                                "Ưu đãi thanh toán: Giảm trực tiếp thêm đến 2 triệu đồng qua thẻ ngân hàng và cổng thanh toán đối tác.",
                                "Chính sách Nova-BuyBack: Cam kết thu lại máy tối thiểu 65% giá trị trong vòng 15 tháng, yên tâm nâng cấp thế hệ tiếp theo."
                        ),
                        null,
                        "/assets/img/products/iphone-duo-3.jpg",
                        "Camera FaceTime ẩn dưới màn hình gập mang lại trải nghiệm tràn viền liền mạch tuyệt đối",
                        null
                )
        );

        List<EditorialFaq> faqs = Arrays.asList(
                new EditorialFaq(
                        "iPhone Duo có dùng được SIM vật lý không?",
                        "Không. iPhone Duo áp dụng thiết kế chỉ dùng eSIM (eSIM-only) trên toàn cầu và không có khay SIM vật lý. Máy cho phép lưu nhiều cấu hình eSIM và duy trì 2 số điện thoại hoạt động song song."
                ),
                new EditorialFaq(
                        "iPhone Duo có Face ID không?",
                        "Không. Khác với dòng Pro, iPhone Duo 256GB tích hợp cảm biến vân tay Touch ID ngay trên nút sườn, giúp mở khóa nhanh và bảo mật nhất quán dù màn hình đang gập hay mở."
                ),
                new EditorialFaq(
                        "iPhone Duo có mấy màu?",
                        "iPhone Duo có hai phiên bản màu cao cấp là Trời Đêm (Night Sky) và Trắng Ánh Sao (Star White), sử dụng khung hợp kim Titan Cấp 5 bóng gương kết hợp ốp bản lề vi phun cát tương phản sang trọng."
                ),
                new EditorialFaq(
                        "Camera FaceTime dưới màn hình trên iPhone Duo hoạt động thế nào?",
                        "Camera FaceTime được ẩn tinh tế dưới lớp màn hình gập bên trong và chỉ kích hoạt khi gọi video hoặc chụp ảnh, giữ cho toàn bộ bề mặt hiển thị 7,6 inch liền mạch không đục lỗ hay khuyết điểm."
                )
        );

        return new EditorialArticle(
                "Sản phẩm minh họa · Thông tin từ danh mục cửa hàng",
                "iPhone Duo Fold • Trải nghiệm màn hình gập",
                "Tham khảo cách sử dụng màn hình gập và so sánh các lựa chọn dung lượng trước khi đặt hàng.",
                highlights,
                sections,
                faqs,
                null
        );
    }

    private EditorialArticle buildMacBookAirProM5() {
        List<String> highlights = Arrays.asList(
                "Chip Apple M5 Pro mạnh mẽ (18 nhân CPU, 20 nhân GPU dò tia thế hệ 3) + RAM 24GB & SSD 1TB siêu tốc",
                "Tích hợp sâu Apple Intelligence xử lý trực tiếp trên máy – bảo mật tuyệt đối dữ liệu cá nhân",
                "Màn hình 16,2 inch Liquid Retina XDR ProMotion 120Hz, sáng đỉnh HDR 1.600 nit & tùy chọn Nano-texture",
                "Pin Li-Po 100Wh bền bỉ tới 24 giờ, đầy đủ 3× Thunderbolt 5 (120Gb/s), MagSafe 3, HDMI, SDXC, Wi-Fi 7 & Bluetooth 6"
        );

        List<EditorialSection> sections = Arrays.asList(
                new EditorialSection(
                        "mac-ai",
                        "Công cụ hỗ trợ mạnh mẽ với Apple Intelligence trên thiết bị",
                        Arrays.asList(
                                "MacBook Pro 16 M5 Pro 18CPU 20GPU 24GB 1TB tích hợp sâu Apple Intelligence, cho phép các tác vụ AI xử lý trực tiếp ngay trên phần cứng. Cách tiếp cận này vừa giữ an toàn tối đa cho dữ liệu cá nhân trong máy, vừa đảm bảo tốc độ phản hồi ổn định mọi lúc.",
                                "Người dùng có thể tinh chỉnh văn bản thông minh, xóa chi tiết thừa trong ảnh bằng công cụ Dọn Dẹp, hay sáng tạo hình ảnh nhanh với Image Playground ngay trên macOS mà không cần cài thêm phần mềm bên ngoài."
                        ),
                        null,
                        null,
                        "/assets/img/products/macbook-pro-m4-1.jpg",
                        "Apple Intelligence tích hợp gốc giúp tăng tốc toàn diện công việc sáng tạo & văn phòng",
                        null
                ),
                new EditorialSection(
                        "mac-chip",
                        "Trang bị chip M5 Pro hiện đại cho hiệu năng vượt trội",
                        Arrays.asList(
                                "Chip Apple M5 Pro sở hữu CPU 18 lõi tối ưu cho các tác vụ tải nặng liên tục như biên dịch mã nguồn, dựng phim 8K hay xử lý dữ liệu lớn. GPU 20 lõi tích hợp công nghệ dò tia thế hệ thứ ba cùng các lõi shader cải tiến giúp dựng mô hình 3D chi tiết và phản hồi mượt mà.",
                                "Neural Engine 16 lõi kết hợp Neural Accelerator trong từng lõi GPU tăng tốc vượt bậc các mô hình AI cục bộ. Đi kèm bộ nhớ RAM hợp nhất 24GB đa nhiệm nhiều ứng dụng nặng song song và ổ cứng SSD 1TB vừa nhanh vừa rộng rãi."
                        ),
                        null,
                        null,
                        "/assets/img/products/macbook-air-m3-15-1.jpg",
                        "Kiến trúc Apple Silicon thế hệ mới: 18 nhân CPU, 20 nhân GPU & Neural Accelerator đột phá",
                        null
                ),
                new EditorialSection(
                        "mac-design",
                        "Thiết kế nhôm nguyên khối bền bỉ, macOS Tahoe & Liquid Glass",
                        Arrays.asList(
                                "Toàn bộ khung vỏ chế tác từ 100% nhôm tái chế với kích thước gọn gàng 35,57 × 24,81 × 1,68 cm, vừa tăng cường độ bền cơ học vừa tối ưu khả năng tản nhiệt khi làm việc cường độ cao.",
                                "Máy vận hành trên giao diện macOS Tahoe và Liquid Glass mới mẻ nhưng vẫn giữ trọn các thao tác quen thuộc, đi kèm hai gam màu tinh tế Bạc (Silver) và Đen Không Gian (Space Black) phù hợp mọi môi trường chuyên nghiệp."
                        ),
                        null,
                        null,
                        "/assets/img/products/macbook-air-m3-1.jpg",
                        "Khung nhôm tái chế 100% sang trọng với hai phiên bản màu Bạc và Đen Không Gian",
                        null
                ),
                new EditorialSection(
                        "mac-battery-display",
                        "Pin 100Wh đến 24 giờ, cổng Thunderbolt 5 & màn hình 16,2 inch XDR 120Hz",
                        Arrays.asList(
                                "Viên pin Li-Po 100Wh theo công bố Apple cho thời lượng sử dụng lên đến 24 giờ (tùy cường độ tác vụ), đặc biệt hiệu năng luôn duy trì ổn định dù chạy pin hay cắm sạc.",
                                "Hệ thống kết nối toàn diện bậc nhất: 3 cổng Thunderbolt 5 (USB-C) băng thông lên tới 120Gb/s, MagSafe 3, HDMI, khe thẻ SDXC, jack tai nghe 3,5mm cùng Wi-Fi 7 và Bluetooth 6 siêu ổn định.",
                                "Màn hình Liquid Retina XDR 16,2 inch (3456 × 2234) hỗ trợ ProMotion 1Hz–120Hz, độ sáng đỉnh HDR 1.600 nit (1.000 nit SDR) cùng tùy chọn kính Nano-texture giảm phản chiếu giúp hiển thị sắc nét ngay dưới ánh nắng trực tiếp."
                        ),
                        Arrays.asList(
                                "3× Thunderbolt 5 (USB-C) tốc độ tới 120Gb/s + MagSafe 3 + HDMI + khe SDXC + jack 3,5mm",
                                "Kết nối không dây thế hệ mới Wi-Fi 7 và Bluetooth 6",
                                "Liquid Retina XDR 16,2\" (3456×2234), ProMotion 120Hz, HDR 1.600 nit & kính Nano-texture"
                        ),
                        null,
                        "/assets/img/products/macbook-pro-m4-2.jpg",
                        "Màn hình Liquid Retina XDR 16,2 inch 120Hz sắc nét cùng hệ cổng Thunderbolt 5 toàn diện",
                        null
                )
        );

        return new EditorialArticle(
                "Hiệu năng chuyên nghiệp · Apple Silicon",
                "MacBook Pro 16 M5 Pro 18CPU 20GPU 24GB 1TB – Sử dụng tiện lợi, hiệu năng vượt trội",
                "Định vị cho nhóm người dùng chuyên nghiệp cần hiệu năng bền bỉ suốt ngày dài, dòng MacBook thế hệ mới kết hợp sức mạnh chip M5 Pro, Apple Intelligence trên thiết bị, màn hình 16,2 inch XDR 120Hz và pin 24 giờ trong thiết kế nhôm nguyên khối tinh gọn.",
                highlights,
                sections,
                Collections.emptyList(),
                "Mua MacBook chính hãng VN/A tại NovaApple Store – hưởng ưu đãi học sinh/sinh viên, trả góp 0% và hỗ trợ cài đặt phần mềm trọn đời."
        );
    }

    private EditorialArticle buildIphone17ProMax() {
        List<String> highlights = Arrays.asList(
                "Chip Apple A19 Pro (CPU 6 lõi, GPU 6 lõi hỗ trợ dò tia phần cứng, Neural Engine 16 lõi)",
                "Bộ 3 camera sau 48MP Pro Fusion zoom chất lượng quang học 8x + camera trước 18MP Center Stage quay kép",
                "Khung nhôm nguyên khối + Ceramic Shield 2 chống trầy 3x, mặt lưng chống nứt 4x – 3 màu Cam Vũ Trụ, Xanh Đậm, Bạc",
                "Pin xem video 37 giờ, sạc nhanh 40W nạp 50% trong 20 phút, iOS 26 Liquid Glass & tùy chọn tới 2TB"
        );

        EditorialTable variantTable = new EditorialTable(
                "4 phiên bản dung lượng lưu trữ của Apple iPhone 17 Pro Max",
                Arrays.asList("Phiên bản", "Định vị sử dụng", "Gợi ý người dùng"),
                Arrays.asList(
                        Arrays.asList("iPhone 17 Pro Max 256GB", "Phiên bản tiêu chuẩn", "Nhu cầu chụp ảnh, mạng xã hội & làm việc hằng ngày"),
                        Arrays.asList("iPhone 17 Pro Max 512GB", "Phiên bản dung lượng cao", "Người hay quay video 4K, cài nhiều game & ứng dụng nặng"),
                        Arrays.asList("iPhone 17 Pro Max 1TB", "Phiên bản lưu trữ lớn", "Nhà sáng tạo nội dung, quay ProRes / vlog du lịch thường xuyên"),
                        Arrays.asList("iPhone 17 Pro Max 2TB", "Phiên bản cao nhất (lần đầu ra mắt)", "Chuyên gia quay phim di động & lưu trữ thư viện media khổng lồ")
                )
        );

        List<EditorialSection> sections = Arrays.asList(
                new EditorialSection(
                        "ip17-design",
                        "Thiết kế khung nhôm chống nứt gấp 4 lần & nút bấm tiện lợi",
                        Arrays.asList(
                                "iPhone 17 Pro Max sử dụng khung nhôm nguyên khối nhẹ, cầm đầm tay và tản nhiệt hiệu quả khi dùng lâu. Mặt trước trang bị kính Ceramic Shield 2 chống trầy tốt hơn gấp 3 lần, mặt lưng dùng Ceramic Shield chống nứt tốt hơn gấp 4 lần thế hệ trước.",
                                "Phía sau nổi bật với cụm camera trải ngang hoàn toàn mới đầy dấu ấn, đi kèm 3 sắc màu thời thượng: Cam Vũ Trụ (Cosmic Orange), Xanh Đậm và Bạc.",
                                "Cạnh phải tích hợp nút Điều khiển Camera giúp mở nhanh máy ảnh và trượt zoom tức thì; cạnh trái là Nút Tác Vụ tùy biến đèn pin, ghi âm hoặc mở app yêu thích; kết hợp Dynamic Island hiển thị gọn gàng tiến trình giao hàng, chỉ đường và cuộc gọi."
                        ),
                        null,
                        null,
                        "/assets/img/products/iphone-17-pro-max-1.jpg",
                        "iPhone 17 Pro Max nổi bật với cụm camera ngang thế hệ mới và 3 màu Cam Vũ Trụ, Xanh Đậm, Bạc",
                        null
                ),
                new EditorialSection(
                        "ip17-screen-chip",
                        "Màn hình 6,9 inch Super Retina XDR 3.000 nit & chip Apple A19 Pro",
                        Arrays.asList(
                                "Màn hình Super Retina XDR 6,9 inch viền siêu mỏng cho không gian giải trí mãn nhãn với độ sáng ngoài trời lên đến 3.000 nit, hiển thị rõ ràng ngay giữa trưa nắng. ProMotion 120Hz đảm bảo cuộn chạm siêu mượt mà vẫn tiết kiệm pin, kết hợp True Tone bảo vệ mắt.",
                                "Sức mạnh đến từ chip Apple A19 Pro (CPU 6 lõi, GPU 6 lõi) xử lý mượt đa nhiệm và dựng video 4K trực tiếp trên máy. Công nghệ dò tia bằng phần cứng tái hiện ánh sáng, bóng đổ game chân thực, còn Neural Engine 16 lõi tăng tốc các tác vụ AI riêng tư ngay trên thiết bị."
                        ),
                        null,
                        null,
                        "/assets/img/products/iphone-17-pro-max-2.jpg",
                        "Màn hình 6,9 inch 3.000 nit siêu sáng kết hợp chip Apple A19 Pro mạnh mẽ",
                        null
                ),
                new EditorialSection(
                        "ip17-camera-ai",
                        "Camera Pro Fusion 48MP zoom quang 8x & bộ 5 tính năng Apple Intelligence",
                        Arrays.asList(
                                "Cả 3 camera sau đều đạt độ phân giải 48MP cho ảnh giàu chi tiết, màu sắc tự nhiên ngay cả khi chụp đêm. Khả năng zoom chất lượng quang học lên đến 8x cùng chống rung nâng cao cực kỳ lý tưởng khi quay concert hay kiến trúc từ xa. Camera trước 18MP Center Stage tự giữ bạn ở giữa khung hình và hỗ trợ quay đồng thời cả camera trước lẫn sau cho vlog du lịch.",
                                "Apple Intelligence tích hợp sâu trong nhiều ứng dụng, ưu tiên bảo vệ quyền riêng tư với 5 trợ thủ đắc lực:"
                        ),
                        Arrays.asList(
                                "Trí tuệ thị giác: Đưa camera vào cây cối, vật thể lạ để tra cứu thông tin tức thì.",
                                "Dịch trực tiếp: Hỗ trợ trò chuyện đa ngôn ngữ qua tin nhắn, cuộc gọi và FaceTime.",
                                "Dọn dẹp: Xóa người lạ, vật thể thừa trong ảnh chỉ sau vài chạm.",
                                "Công cụ viết: Kiểm tra ngữ pháp, tóm tắt email và tùy chỉnh giọng văn linh hoạt.",
                                "Genmoji: Tự tạo biểu tượng cảm xúc độc nhất vô nhị từ vài dòng mô tả."
                        ),
                        null,
                        "/assets/img/products/iphone-17-pro-max-3.jpg",
                        "Hệ thống 3 camera sau 48MP zoom 8x cùng Apple Intelligence thông minh trên iOS 26",
                        null
                ),
                new EditorialSection(
                        "ip17-battery-tiers",
                        "Pin 37 giờ, sạc nhanh 40W, iOS 26 Liquid Glass & 4 phiên bản tới 2TB",
                        Arrays.asList(
                                "iPhone 17 Pro Max cho thời lượng xem video ấn tượng đến 37 giờ (hoặc khoảng 33 giờ xem trực tuyến). Củ sạc từ 40W trở lên giúp nạp 50% pin chỉ trong khoảng 20 phút, đồng thời hỗ trợ sạc không dây MagSafe đến 25W, Qi2 và Qi.",
                                "Máy cài sẵn iOS 26 với giao diện Liquid Glass trong trẻo, kết nối siêu tốc 5G, Wi-Fi 7, Bluetooth 6 cùng nano-SIM và eSIM giúp tách biệt thuận tiện 2 số liên lạc công việc – cá nhân trên cùng một thiết bị."
                        ),
                        null,
                        null,
                        "/assets/img/products/iphone-17-pro-max-4.jpg",
                        "Pin bền bỉ 37 giờ, sạc nhanh 50% trong 20 phút và lần đầu tiên mở rộng bộ nhớ lên 2TB",
                        variantTable
                )
        );

        return new EditorialArticle(
                "Tư vấn chọn mua · Chính hãng VN/A",
                "Điện thoại iPhone 17 Pro Max có đáng mua ở thời điểm hiện tại?",
                "Có! iPhone 17 Pro Max là lựa chọn rất đáng cân nhắc nhờ chip Apple A19 Pro mạnh mẽ, bộ 3 camera 48MP zoom 8x, thời lượng pin ấn tượng lên tới 37 giờ phát video và thiết kế cụm camera ngang cùng sắc Cam Vũ Trụ cực nổi bật.",
                highlights,
                sections,
                Collections.emptyList(),
                "Sở hữu iPhone 17 Pro Max chính hãng VN/A tại NovaApple Store với giá tốt nhất dịp Tết Bính Ngọ 2026, giao nhanh 2H miễn phí & trả góp 0%."
        );
    }
}
