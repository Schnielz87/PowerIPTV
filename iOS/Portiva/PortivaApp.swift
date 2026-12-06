import SwiftUI
import AVFoundation

@main
struct PortivaApp: App {
    @StateObject private var app = AppState()
    @State private var splash = true

    var body: some Scene {
        WindowGroup {
            ZStack {
                RootView().environmentObject(app)
                if splash { SplashView { splash = false } }
            }
            .preferredColorScheme(.dark)
            .tint(Brand.cyan)
        }
    }
}

/**
 * Start-Animation "Lichtsprung" mit Kinosaal-Streicher-Klang (wie Android, Windows und Samsung):
 * Lichtstreifen rasen heran, Blitz, Logo und Schriftzug erscheinen, dann fliegt das Logo auf den
 * Zuschauer zu, die Streifen rasen nach aussen weg und die Startseite kommt (gut 3,7 s). Tippen ueberspringt.
 */
struct SplashView: View {
    var onFinished: () -> Void
    @State private var start = Date()
    @State private var player: AVAudioPlayer?
    @State private var stars: [SplashStar] = SplashStar.make()

    var body: some View {
        TimelineView(.animation) { tl in
            let t = tl.date.timeIntervalSince(start)
            ZStack {
                Canvas { g, size in drawWarp(&g, size, t) }.ignoresSafeArea()
                VStack(spacing: 18) {
                    Image("Logo").resizable().scaledToFit().frame(width: 150, height: 150)
                        .scaleEffect(logoScale(t)).opacity(logoAlpha(t))
                    VStack(spacing: 18) {
                        // Gross und leuchtend "PowerIPTV" (zweifarbig), darunter klein "by Portiva©"
                        HStack(spacing: 0) {
                            Text("Power").foregroundColor(Brand.cyan)
                            Text("IPTV").foregroundColor(.white)
                        }
                        .font(.system(size: 40, weight: .black)).tracking(2)
                        .shadow(color: Brand.cyan.opacity(0.75), radius: 12)
                        .opacity(ease(seg(t, 1.75, 2.35)) * (1 - seg(t, 2.7, 2.96)))
                        .offset(y: 18 * seg(t, 2.7, 2.96))
                        HStack(alignment: .top, spacing: 1) {
                            Text("by Portiva").font(.title3.weight(.semibold))
                            Text("©").font(.footnote.weight(.semibold))
                        }
                        .foregroundColor(.white.opacity(0.85))
                        .opacity(ease(seg(t, 2.05, 2.65)) * (1 - seg(t, 2.7, 2.92)))
                        .offset(y: 18 * seg(t, 2.7, 2.92))
                    }
                }
            }
            .opacity(1 - seg(t, 3.35, 3.75))
        }
        .contentShape(Rectangle())
        .onTapGesture { onFinished() }
        .onAppear {
            start = Date()
            if let url = Bundle.main.url(forResource: "intro_sound", withExtension: "m4a"),
               let p = try? AVAudioPlayer(contentsOf: url) {
                p.volume = 0.85
                p.play()
                player = p
            }
        }
        .task {
            try? await Task.sleep(nanoseconds: 3_750_000_000)
            onFinished()
        }
    }

    private func seg(_ t: Double, _ from: Double, _ to: Double) -> Double { min(1, max(0, (t - from) / (to - from))) }
    private func ease(_ v: Double) -> Double { 1 - pow(1 - v, 3) }
    private func logoScale(_ t: Double) -> Double {
        let inP = ease(seg(t, 1.38, 2.28)), settle = ease(seg(t, 2.15, 2.85)), leave = pow(seg(t, 2.85, 3.5), 2.2)
        return 0.6 + 0.46 * inP - 0.06 * settle + 6 * leave
    }
    private func logoAlpha(_ t: Double) -> Double { ease(seg(t, 1.38, 2.28)) * (1 - pow(seg(t, 2.85, 3.5), 2.2)) }

    private func drawWarp(_ g: inout GraphicsContext, _ size: CGSize, _ t: Double) {
        let rect = Path(CGRect(origin: .zero, size: size))
        g.fill(rect, with: .color(Brand.background))
        let cx = size.width / 2, cy = size.height / 2, reach = max(size.width, size.height)
        func streaks(_ sp: Double, _ outward: Bool, _ alpha: Double) {
            for s in stars {
                let d = outward ? (s.dist * 0.6 + sp * 1.6).truncatingRemainder(dividingBy: 1.6)
                    : ((s.dist - sp * 1.4).truncatingRemainder(dividingBy: 1.4) + 1.4).truncatingRemainder(dividingBy: 1.4)
                let r1 = d * reach, r2 = r1 + 20 + sp * 260
                let a = max(0, alpha * min(1, d * 2))
                if a < 0.01 { continue }
                var line = Path()
                line.move(to: CGPoint(x: cx + cos(s.angle) * r1, y: cy + sin(s.angle) * r1))
                line.addLine(to: CGPoint(x: cx + cos(s.angle) * r2, y: cy + sin(s.angle) * r2))
                g.stroke(line, with: .color(s.color.opacity(a)), style: StrokeStyle(lineWidth: 1 + sp * 2, lineCap: .round))
            }
        }
        if t < 1.35 {
            streaks(pow(t / 1.35, 2.4), false, 1)
        } else if t < 2.85 {
            g.fill(rect, with: .radialGradient(Gradient(colors: [Color(red: 0.48, green: 0.88, blue: 1).opacity(0.28), .clear]),
                                              center: CGPoint(x: cx, y: cy), startRadius: 0, endRadius: size.width * 0.45))
            let flash = 1 - seg(t, 1.35, 1.85)
            if flash > 0 { g.fill(rect, with: .color(.white.opacity(flash))) }
        } else if t < 3.6 {
            let p = seg(t, 2.85, 3.6)
            streaks(pow(p, 0.7), true, 1 - p)
        }
    }
}

struct SplashStar {
    let angle: Double
    let dist: Double
    let color: Color

    static func make() -> [SplashStar] {
        (0..<300).map { _ in
            let c = Double.random(in: 0..<1)
            let color = c < 0.2 ? Color(red: 1, green: 0.85, blue: 0.63) : c < 0.6 ? Color(red: 0.48, green: 0.88, blue: 1) : Color(red: 0.16, green: 0.48, blue: 1)
            return SplashStar(angle: Double.random(in: 0..<6.283), dist: 0.15 + Double.random(in: 0..<1.2), color: color)
        }
    }
}

/** Startseite oder Zugangsauswahl; Player als Vollbild darueber. */
struct RootView: View {
    @EnvironmentObject var app: AppState
    @State private var path = NavigationPath()

    var body: some View {
        ZStack {
            NavigationStack(path: $path) {
                Group {
                    if app.profile == nil { ProfilesView(first: true) } else { HomeView() }
                }
                .navigationDestination(for: Route.self) { r in r.view }
            }
            .environment(\.goHome) { path = NavigationPath() }
            .fullScreenCover(item: $app.playing) { e in PlayerScreen(entry: e).environmentObject(app) }
            .sheet(item: $app.listPickerFor) { i in ListPickerSheet(item: i).environmentObject(app) }
            .onReceive(app.link.$received) { r in
                // Zugang vom Handy empfangen -> aktivieren und zur Startseite
                if let p = r { app.activate(p); app.link.received = nil; path = NavigationPath(); app.show("Zugang „\(p.name)“ übernommen") }
            }
            if let t = app.toast, app.playing == nil {
                Text(t).foregroundColor(.white).padding(.horizontal, 18).padding(.vertical, 10)
                    .background(Capsule().fill(Brand.surface.opacity(0.97)).overlay(Capsule().stroke(Brand.accent)))
                    .frame(maxHeight: .infinity, alignment: .bottom).padding(.bottom, 40)
            }
        }
        .background(Brand.background.ignoresSafeArea())
    }
}

/** Navigationsziele. */
enum Route: Hashable {
    case browse(ContentType)
    case detail(ContentItem)
    case search
    case favorites
    case epg
    case profiles
    case settings
    case update
    case mediathek

    @ViewBuilder var view: some View {
        switch self {
        case .browse(let t): BrowseView(type: t)
        case .detail(let i): DetailView(item: i)
        case .search: SearchView()
        case .favorites: FavoritesView()
        case .epg: EpgView()
        case .profiles: ProfilesView(first: false)
        case .settings: SettingsView()
        case .update: UpdateView()
        case .mediathek: MediathekView()
        }
    }
}
