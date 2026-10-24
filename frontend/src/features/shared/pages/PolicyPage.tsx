import { Link, Navigate, useParams } from 'react-router-dom'
import { ArrowLeft } from 'lucide-react'

interface PolicyDoc {
  title: string
  updatedAt: string
  sections: { heading: string; paragraphs: string[] }[]
}

const POLICIES: Record<string, PolicyDoc> = {
  'dieu-khoan': {
    title: 'Điều khoản sử dụng',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: '1. Chấp nhận các điều khoản',
        paragraphs: [
          'Bằng việc truy cập và sử dụng website Novera, quý khách đã đồng ý tuân thủ các điều khoản và điều kiện được nêu tại đây.',
          'Novera có quyền thay đổi, chỉnh sửa, thêm hoặc lược bỏ bất kỳ phần nào trong Quy định và Điều kiện sử dụng, vào bất cứ lúc nào. Các thay đổi có hiệu lực ngay khi được đăng trên trang web mà không cần thông báo trước.',
        ],
      },
      {
        heading: '2. Quyền và trách nhiệm của khách hàng',
        paragraphs: [
          'Quý khách phải đảm bảo độ tuổi hợp pháp để thực hiện các giao dịch mua bán theo quy định pháp luật Việt Nam.',
          'Khách hàng có trách nhiệm bảo mật thông tin tài khoản và mật khẩu. Novera không chịu trách nhiệm đối với những thiệt hại hoặc mất mát phát sinh từ việc quý khách không tuân thủ quy định bảo mật.',
        ],
      },
      {
        heading: '3. Thông tin sản phẩm và giá cả',
        paragraphs: [
          'Novera cam kết cung cấp thông tin chi tiết và chính xác nhất cho từng sản phẩm. Tuy nhiên, đôi khi vẫn có những sai sót ngoài ý muốn. Nếu sản phẩm quý khách nhận được không đúng như mô tả, quý khách có quyền đổi trả theo chính sách của chúng tôi.',
          'Giá sản phẩm niêm yết trên website là giá bán cuối cùng đã bao gồm thuế Giá trị gia tăng (VAT). Giá có thể thay đổi tùy thời điểm và chương trình khuyến mãi.',
        ],
      },
    ],
  },
  'bao-mat-thong-tin': {
    title: 'Chính sách bảo mật thông tin cá nhân',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: '1. Mục đích và phạm vi thu thập',
        paragraphs: [
          'Novera thu thập thông tin cá nhân của khách hàng bao gồm: Họ tên, email, số điện thoại, địa chỉ nhận hàng nhằm mục đích xử lý đơn hàng, liên hệ giao hàng và cung cấp các dịch vụ chăm sóc khách hàng tốt nhất.',
        ],
      },
      {
        heading: '2. Phạm vi sử dụng thông tin',
        paragraphs: [
          'Chúng tôi sử dụng thông tin khách hàng cung cấp để:',
          '- Giao các đơn hàng quý khách đã đặt trên Novera.',
          '- Thông báo về việc giao hàng và hỗ trợ khách hàng.',
          '- Cung cấp thông tin liên quan đến sản phẩm và chương trình khuyến mãi nếu quý khách đăng ký nhận tin.',
        ],
      },
      {
        heading: '3. Cam kết bảo mật',
        paragraphs: [
          'Thông tin cá nhân của quý khách được Novera cam kết bảo mật tuyệt đối theo chính sách bảo vệ thông tin cá nhân. Chúng tôi không chia sẻ, bán, hoặc cho thuê thông tin cá nhân của quý khách cho bất kỳ bên thứ ba nào ngoại trừ các đối tác vận chuyển để thực hiện việc giao hàng.',
        ],
      },
    ],
  },
  'bao-mat-thanh-toan': {
    title: 'Chính sách bảo mật thanh toán',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: '1. Tiêu chuẩn bảo mật',
        paragraphs: [
          'Hệ thống thanh toán của Novera được kết nối với các đối tác cổng thanh toán uy tín, tuân thủ nghiêm ngặt các tiêu chuẩn bảo mật dữ liệu công nghiệp (PCI DSS).',
          'Mọi thông tin giao dịch thanh toán trực tuyến của khách hàng đều được mã hóa và bảo mật an toàn.',
        ],
      },
      {
        heading: '2. Nguyên tắc an toàn',
        paragraphs: [
          'Novera không lưu trữ trực tiếp thông tin thẻ tín dụng/ghi nợ của khách hàng trên máy chủ của chúng tôi. Việc xử lý thanh toán được thực hiện hoàn toàn bởi các cổng thanh toán đối tác.',
          'Khách hàng tuyệt đối không cung cấp thông tin tài khoản ngân hàng, mã OTP cho bất kỳ ai qua điện thoại hoặc tin nhắn để tránh rủi ro gian lận.',
        ],
      },
    ],
  },
  'gioi-thieu': {
    title: 'Giới thiệu Novera',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: 'Tầm nhìn và Sứ mệnh',
        paragraphs: [
          'Novera là điểm đến lý tưởng cho những người yêu sách, với sứ mệnh lan tỏa tri thức và văn hóa đọc đến mọi miền đất nước. Chúng tôi không ngừng nỗ lực để mang đến những tác phẩm giá trị nhất với trải nghiệm mua sắm tiện lợi và hiện đại.',
        ],
      },
      {
        heading: 'Sản phẩm và Dịch vụ',
        paragraphs: [
          'Novera tự hào cung cấp hàng chục ngàn tựa sách đa dạng từ văn học, kinh tế, thiếu nhi đến ngoại ngữ, khoa học kỹ thuật. Bên cạnh đó, hệ thống AI Assistant độc quyền của Novera sẵn sàng hỗ trợ bạn tìm kiếm và tư vấn những cuốn sách phù hợp nhất với sở thích cá nhân.',
        ],
      },
    ],
  },
  'he-thong-nha-sach': {
    title: 'Hệ thống nhà sách Novera',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: 'Mạng lưới cửa hàng',
        paragraphs: [
          'Bên cạnh nền tảng thương mại điện tử hiện đại, Novera tự hào sở hữu chuỗi cửa hàng vật lý trải dài khắp các thành phố lớn. Mỗi nhà sách Novera đều được thiết kế với không gian mở, yên tĩnh, tạo nguồn cảm hứng đọc sách tuyệt vời cho khách hàng.',
        ],
      },
      {
        heading: 'Trải nghiệm không gian',
        paragraphs: [
          'Tại các nhà sách Novera, quý khách không chỉ được trực tiếp chạm vào những trang sách mới thơm mùi giấy, mà còn có thể tham gia các buổi giao lưu tác giả, workshop văn hóa và khu vực cà phê sách thân thiện.',
        ],
      },
    ],
  },
  'ho-tro': {
    title: 'Hỗ trợ khách hàng',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: '1. Kênh liên hệ',
        paragraphs: [
          'Đội ngũ chăm sóc khách hàng của Novera luôn sẵn sàng hỗ trợ quý khách qua các kênh:',
          '- Hotline: Gọi ngay cho chúng tôi theo số điện thoại ở cuối trang.',
          '- Email: Gửi yêu cầu qua địa chỉ email hỗ trợ.',
          '- Trợ lý ảo AI: Sử dụng bong bóng chat AI trực tiếp trên website để được giải đáp nhanh chóng 24/7.',
        ],
      },
      {
        heading: '2. Hướng dẫn đặt hàng & thanh toán',
        paragraphs: [
          'Quý khách có thể dễ dàng tìm kiếm sản phẩm, thêm vào giỏ hàng và tiến hành thanh toán. Novera hỗ trợ đa dạng phương thức thanh toán: COD, Chuyển khoản ngân hàng, Thẻ tín dụng/ATM.',
        ],
      },
    ],
  },
  'doi-tra': {
    title: 'Chính sách đổi - trả - hoàn tiền',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: '1. Điều kiện đổi trả',
        paragraphs: [
          'Novera hỗ trợ đổi trả sản phẩm trong vòng 7 ngày kể từ ngày nhận hàng với các lý do: Sản phẩm bị lỗi từ nhà xuất bản, hư hỏng trong quá trình vận chuyển, hoặc giao sai sản phẩm so với đơn đặt hàng.',
          'Sản phẩm đổi trả phải còn nguyên vẹn, không có dấu hiệu đã qua sử dụng, và giữ nguyên tem mác (nếu có).',
        ],
      },
      {
        heading: '2. Quy trình đổi trả',
        paragraphs: [
          'Bước 1: Quý khách liên hệ với bộ phận CSKH của Novera qua Hotline hoặc Email, cung cấp mã đơn hàng và video/hình ảnh tình trạng sản phẩm.',
          'Bước 2: Novera xác nhận và hướng dẫn quý khách gửi trả hàng về kho.',
          'Bước 3: Sau khi nhận và kiểm tra hàng hoàn, Novera sẽ tiến hành gửi sản phẩm mới thay thế hoặc hoàn tiền theo phương thức thanh toán ban đầu của quý khách.',
        ],
      },
    ],
  },
  'bao-hanh': {
    title: 'Chính sách bảo hành - bồi hoàn',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: '1. Điều kiện bảo hành',
        paragraphs: [
          'Chính sách bảo hành áp dụng cho các sản phẩm đặc thù (như máy đọc sách, văn phòng phẩm điện tử) có phiếu bảo hành chính hãng đi kèm.',
          'Novera cam kết hỗ trợ khách hàng bảo hành sản phẩm theo đúng quy định của nhà sản xuất.',
        ],
      },
      {
        heading: '2. Chính sách bồi hoàn',
        paragraphs: [
          'Trong trường hợp đơn hàng đã thanh toán trước bị thất lạc trong quá trình vận chuyển, hoặc sản phẩm đổi trả hết hàng, Novera cam kết bồi hoàn 100% giá trị sản phẩm cho quý khách trong thời gian sớm nhất (thường từ 3-5 ngày làm việc).',
        ],
      },
    ],
  },
  'van-chuyen': {
    title: 'Chính sách vận chuyển',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: '1. Thời gian giao hàng',
        paragraphs: [
          'Novera hợp tác với các đơn vị vận chuyển uy tín để giao hàng tận nơi trên toàn quốc.',
          '- Khu vực nội thành các thành phố lớn: Thời gian giao hàng dự kiến từ 1 - 2 ngày làm việc.',
          '- Khu vực ngoại thành và các tỉnh khác: Thời gian giao hàng dự kiến từ 3 - 5 ngày làm việc.',
        ],
      },
      {
        heading: '2. Cước phí vận chuyển',
        paragraphs: [
          'Cước phí vận chuyển sẽ được hệ thống tính toán tự động dựa trên khối lượng đơn hàng và khoảng cách địa lý. Khách hàng sẽ thấy rõ phí vận chuyển tại bước Thanh toán trước khi xác nhận đơn hàng.',
          'Novera thường xuyên có các mã ưu đãi giảm phí vận chuyển, quý khách nhớ theo dõi để không bỏ lỡ.',
        ],
      },
    ],
  },
  'khach-si': {
    title: 'Chính sách khách sỉ',
    updatedAt: '08/10/2026',
    sections: [
      {
        heading: '1. Đối tượng áp dụng',
        paragraphs: [
          'Chính sách khách sỉ dành cho các cơ quan, trường học, thư viện, doanh nghiệp hoặc cá nhân có nhu cầu mua số lượng lớn để làm quà tặng, giải thưởng hoặc phân phối lại.',
        ],
      },
      {
        heading: '2. Quyền lợi khách sỉ',
        paragraphs: [
          'Khách hàng sỉ của Novera sẽ được hưởng mức chiết khấu cực kỳ hấp dẫn, dựa trên tổng giá trị đơn hàng.',
          'Được ưu tiên xử lý đơn hàng, hỗ trợ xuất hóa đơn VAT đầy đủ và chính sách công nợ linh hoạt (tùy theo hợp đồng thỏa thuận).',
        ],
      },
      {
        heading: '3. Cách thức đăng ký',
        paragraphs: [
          'Để trở thành đối tác sỉ của Novera, quý khách vui lòng liên hệ qua Email: b2b@novera.vn hoặc gọi điện thoại trực tiếp đến Hotline dành cho doanh nghiệp. Bộ phận phụ trách sẽ liên hệ lại để tư vấn và báo giá chi tiết.',
        ],
      },
    ],
  },
}

export function PolicyPage() {
  const { slug } = useParams<{ slug: string }>()
  const policy = slug ? POLICIES[slug] : undefined

  if (!policy) return <Navigate to="/" replace />

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <Link
        to="/"
        className="inline-flex items-center gap-1.5 text-sm font-semibold text-primary hover:underline"
      >
        <ArrowLeft className="h-4 w-4" />
        Về trang chủ
      </Link>

      <div className="space-y-1 border-b border-border/60 pb-4">
        <h1 className="text-2xl font-extrabold tracking-tight text-foreground">{policy.title}</h1>
        <p className="text-xs text-muted-foreground">Cập nhật lần cuối: {policy.updatedAt}</p>
      </div>

      <div className="space-y-6">
        {policy.sections.map((section) => (
          <section key={section.heading} className="space-y-2">
            <h2 className="text-base font-bold text-foreground">{section.heading}</h2>
            {section.paragraphs.map((paragraph, index) => (
              <p key={index} className="text-sm leading-relaxed text-muted-foreground">
                {paragraph}
              </p>
            ))}
          </section>
        ))}
      </div>
    </div>
  )
}
