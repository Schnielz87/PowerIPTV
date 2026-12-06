import SwiftUI

/** Startseite wie Android: grosse Kacheln, Weiterschauen, kleine Kacheln, Benutzer-Maennchen. */
struct HomeView: View {
    @EnvironmentObject var app: AppState
    @State private var showSwitch = false
    @State private var showMessage = false
    @AppStorage("portiva.serverMsgSeen") private var seenMessage = ""

    private let columns = [GridItem(.adaptive(minimum: 150), spacing: 12)]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                // Kopfzeile
                HStack(spacing: 12) {
                    Image("Logo").resizable().scaledToFit().frame(width: 40, height: 40).clipShape(RoundedRectangle(cornerRadius: 8))
                    // Uhrzeit mit Wochentag und Datum neben dem Logo
                    TimelineView(.everyMinute) { ctx in
                        VStack(alignment: .leading, spacing: 0) {
                            Text(ctx.date, format: .dateTime.hour(.twoDigits(amPM: .omitted)).minute(.twoDigits))
                                .font(.headline.bold()).monospacedDigit()
                            Text(ctx.date.formatted(.dateTime.weekday(.abbreviated).day(.twoDigits).month(.twoDigits).locale(Locale(identifier: "de_DE"))))
                                .font(.caption2).foregroundColor(.secondary).lineLimit(1)
                        }
                    }
                    if let a = app.account {
                        Text([a.expiresAt.map { "Gültig bis \($0.formatted(date: .numeric, time: .omitted))" },
                              a.maxConnections.map { "\($0) \($0 == 1 ? "Verbindung" : "Verbindungen")" }].compactMap { $0 }.joined(separator: " · "))
                            .font(.caption).foregroundColor(.secondary)
                    }
                    Spacer()
                    NavigationLink(value: Route.search) { Image(systemName: "magnifyingglass").font(.title3) }
                    Button { showSwitch = true } label: {
                        HStack(spacing: 6) { Image(systemName: "person.fill"); Text(app.profile?.name ?? "").lineLimit(1) }
                            .font(.subheadline).padding(.horizontal, 12).padding(.vertical, 8).background(Capsule().fill(Brand.surface))
                    }
                }
                // Mitteilung vom Server (Anbieter)
                if let msg = app.account?.message {
                    Button { showMessage = true } label: {
                        HStack(alignment: .top, spacing: 10) {
                            Image(systemName: "envelope.fill").foregroundColor(.orange)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Mitteilung vom Anbieter").font(.subheadline.bold())
                                Text(msg).font(.caption).foregroundColor(.secondary).lineLimit(2).multilineTextAlignment(.leading)
                            }
                            Spacer()
                        }
                        .padding(12).background(RoundedRectangle(cornerRadius: 12).fill(Brand.surface))
                    }
                    .buttonStyle(.plain)
                    .onAppear { if seenMessage != msg { showMessage = true } }
                    .alert("Mitteilung vom Anbieter", isPresented: $showMessage) {
                        Button("OK") { seenMessage = msg }
                    } message: { Text(msg) }
                }
                // Grosse Kacheln
                HStack(spacing: 12) {
                    bigTile("LIVE TV", "Sender & TV-Guide", "live_tv_collage", .LIVE, [Color(red: 0.12, green: 0.42, blue: 1), Color(red: 0.04, green: 0.15, blue: 0.28)])
                    bigTile("FILME", "Filme & Neuheiten", "movies_collage", .MOVIE, [Color(red: 0.48, green: 0.24, blue: 1), Color(red: 0.11, green: 0.08, blue: 0.31)])
                    bigTile("SERIEN", "Serien & Staffeln", "series_collage", .SERIES, [Color(red: 0.05, green: 0.54, blue: 0.54), Color(red: 0.04, green: 0.15, blue: 0.28)])
                }
                .frame(height: 150)

                if let lib = app.library {
                    let cont = Array(lib.continueWatching.prefix(15))
                    if !cont.isEmpty {
                        Text("Weiterschauen").font(.headline)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 12) {
                                ForEach(cont) { h in
                                    Button { resume(h) } label: {
                                        ItemCard(item: h.item, progress: min(1, h.position / max(h.duration, 1))).frame(width: 120)
                                    }
                                    // Lange druecken: einzeln entfernen
                                    .contextMenu {
                                        Button(role: .destructive) { lib.removeHistory(h.item) } label: { Label("Aus „Weiterschauen“ entfernen", systemImage: "xmark.circle") }
                                    }
                                }
                            }
                        }
                    }
                    let live = Array(lib.history.filter { $0.item.type == .LIVE }.prefix(15))
                    if !live.isEmpty {
                        Text("Zuletzt gesehene Sender").font(.headline)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 12) {
                                ForEach(live) { h in
                                    Button { app.play([app.entry(for: h.item)]) } label: { ItemCard(item: h.item).frame(width: 140) }
                                        .contextMenu {
                                            Button(role: .destructive) { lib.removeHistory(h.item) } label: { Label("Aus „Zuletzt gesehen“ entfernen", systemImage: "xmark.circle") }
                                        }
                                }
                            }
                        }
                    }
                }

                // Kleine Kacheln
                LazyVGrid(columns: columns, spacing: 12) {
                    smallTile("magnifyingglass", "Suche", .search)
                    Button { app.source?.clearCache(); app.show("Playlist wird neu geladen …") } label: { tileLabel("arrow.clockwise", "Playlist aktualisieren") }
                    smallTile("calendar", "TV-Guide (EPG)", .epg)
                    smallTile("play.tv.fill", "Mediathek (ARD, ZDF …)", .mediathek)
                    smallTile("heart.fill", "Favoriten & Listen", .favorites)
                    smallTile("person.2.fill", "Benutzer wechseln", .profiles)
                    smallTile("gearshape.fill", "Einstellungen", .settings)
                    smallTile("arrow.down.circle.fill", "Update", .update)
                }
            }
            .padding(16)
        }
        .background(Brand.background.ignoresSafeArea())
        .navigationBarHidden(true)
        .sheet(isPresented: $showSwitch) {
            ProfileSwitchSheet().environmentObject(app).presentationDetents([.medium, .large])
        }
    }

    private func resume(_ h: HistoryEntry) {
        if let ep = h.episode { app.play([app.entry(for: ep, series: h.item)]) } else { app.play([app.entry(for: h.item)]) }
    }

    /** Grosse Kachel wie Android/Windows/Samsung: Bild, Farbton, abgedunkelte Mitte, Symbol + Titel. */
    private func bigTile(_ title: String, _ sub: String, _ image: String, _ type: ContentType, _ colors: [Color]) -> some View {
        NavigationLink(value: Route.browse(type)) {
            ZStack {
                LinearGradient(colors: colors, startPoint: .topLeading, endPoint: .bottomTrailing)
                GeometryReader { g in
                    Image(image).resizable().scaledToFill().frame(width: g.size.width, height: g.size.height).clipped()
                }
                LinearGradient(colors: [colors[0].opacity(0.35), colors[1].opacity(0.65)], startPoint: .topLeading, endPoint: .bottomTrailing)
                RadialGradient(colors: [Color.black.opacity(0.55), .clear], center: .center, startRadius: 5, endRadius: 140)
                VStack(spacing: 4) {
                    Image(systemName: type == .LIVE ? "play.tv" : type == .MOVIE ? "film" : "play.rectangle.on.rectangle")
                        .font(.system(size: 30, weight: .semibold)).foregroundColor(.white)
                    Text(title).font(.title3.weight(.heavy)).foregroundColor(.white).shadow(color: .black.opacity(0.8), radius: 6, y: 2)
                    Text(sub).font(.caption2).foregroundColor(.white.opacity(0.85)).lineLimit(1)
                }.padding(8)
            }
            .clipShape(RoundedRectangle(cornerRadius: 18))
        }
    }

    private func smallTile(_ icon: String, _ label: String, _ route: Route) -> some View {
        NavigationLink(value: route) { tileLabel(icon, label) }
    }

    private func tileLabel(_ icon: String, _ label: String) -> some View {
        VStack(spacing: 8) {
            Image(systemName: icon).font(.title2).foregroundColor(Brand.cyan)
            Text(label).font(.subheadline).foregroundColor(.white).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity, minHeight: 90)
        .background(RoundedRectangle(cornerRadius: 16).fill(Brand.surface))
    }
}

/**
 * Benutzer wechseln mit Belegung: fragt beim Oeffnen jeden Xtream-Zugang beim Anbieter ab
 * (gruen frei, gelb teilweise belegt, rot in Benutzung, grau unbekannt).
 */
struct ProfileSwitchSheet: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) private var dismiss
    @State private var usage: [String: AccountInfo?] = [:]

    var body: some View {
        NavigationStack {
            List(app.profiles) { p in
                Button {
                    if p.id != app.profile?.id { app.activate(p) }
                    dismiss()
                } label: {
                    HStack {
                        Image(systemName: "person.fill").foregroundColor(p.id == app.profile?.id ? Brand.cyan : .secondary)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(p.name).fontWeight(p.id == app.profile?.id ? .bold : .regular)
                                .foregroundColor(p.id == app.profile?.id ? Brand.cyan : .white)
                            if p.type == .XTREAM { usageLine(p) }
                        }
                        Spacer()
                        if p.id == app.profile?.id { Image(systemName: "checkmark").foregroundColor(Brand.cyan) }
                    }
                }
                .listRowBackground(Brand.surface)
            }
            .scrollContentBackground(.hidden)
            .background(Brand.background)
            .navigationTitle("Benutzer wechseln")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Schließen") { dismiss() } } }
        }
        .task {
            // Solange die Liste offen ist: alle 5 Sekunden neu fragen (endet beim Schliessen automatisch)
            while !Task.isCancelled {
                await load()
                try? await Task.sleep(nanoseconds: 5_000_000_000)
            }
        }
    }

    @ViewBuilder private func usageLine(_ p: Profile) -> some View {
        let (text, color): (String, Color) = {
            guard let entry = usage[p.id] else { return ("prüfe Belegung …", .secondary) }
            guard let acc = entry, let active = acc.activeConnections else { return ("Belegung unbekannt", .secondary) }
            let max = acc.maxConnections ?? 0
            if active <= 0 { return ("frei", .green) }
            if max <= 0 { return ("\(active) in Benutzung", .yellow) }
            if active >= max { return ("in Benutzung (\(active) von \(max))", .red) }
            return ("\(active) von \(max) belegt – noch frei", .yellow)
        }()
        HStack(spacing: 6) {
            Circle().fill(color).frame(width: 8, height: 8)
            Text(text).font(.caption).foregroundColor(color)
        }
    }

    @MainActor private func load() async {
        let list = app.profiles.filter { $0.type == .XTREAM }
        await withTaskGroup(of: (String, AccountInfo?).self) { group in
            for p in list {
                group.addTask {
                    let src = makeSource(p, liveExt: { "ts" })
                    let info = try? await src.authenticate()
                    return (p.id, info)
                }
            }
            for await (id, info) in group { usage[id] = .some(info) }
        }
    }
}
