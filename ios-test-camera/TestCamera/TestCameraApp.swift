import ARKit
import AVFoundation
import SwiftUI

/// Appli d'essai : mesure si le suivi par caméra (ARKit) tient dans une galerie sombre.
/// Aucune image ni vidéo n'est enregistrée, rien n'est envoyé.
@main
struct TestCameraApp: App {
    var body: some Scene { WindowGroup { EcranTest() } }
}

final class Suivi: NSObject, ObservableObject, ARSessionDelegate {
    enum Phase { case pret, marche, fini }

    @Published var phase = Phase.pret
    @Published var distance = 0.0          // mètres parcourus, à plat
    @Published var ecartDepart = 0.0       // distance entre la position mesurée et le départ
    @Published var trace: [CGPoint] = []   // vue de dessus, en mètres
    @Published var etat = "En attente"
    @Published var suiviBon = false
    @Published var reperes = 0             // détails visibles par la caméra
    @Published var lumiere = 0.0           // estimation d'ARKit, environ 1000 dans une pièce bien éclairée
    @Published var duree = 0.0
    @Published var dureePerdue = 0.0
    @Published var sauts = 0               // corrections brusques de position
    @Published var lampe = false
    @Published var message = ""
    @Published var batterie = 0            // points de batterie consommés

    private let arSession = ARSession()
    private var origine: simd_float3?
    private var dernierPoint: simd_float3?
    private var precedente: simd_float3?
    private var dernierTemps: TimeInterval?
    private var dernierAffichage: TimeInterval = 0
    private var batterieDepart: Float = -1
    private var bonAvant = false

    override init() {
        super.init()
        arSession.delegate = self   // appels sur le fil principal
        UIDevice.current.isBatteryMonitoringEnabled = true
    }

    func demarrer() {
        message = ""
        guard ARWorldTrackingConfiguration.isSupported else {
            message = "Cet appareil ne permet pas le suivi par caméra."
            return
        }
        AVCaptureDevice.requestAccess(for: .video) { accord in
            DispatchQueue.main.async {
                if accord { self.lancer() }
                else { self.message = "Caméra refusée. Autorise-la dans Réglages > Confidentialité et sécurité > Appareil photo." }
            }
        }
    }

    private func lancer() {
        distance = 0; ecartDepart = 0; trace = []; duree = 0; dureePerdue = 0; sauts = 0; batterie = 0
        origine = nil; dernierPoint = nil; precedente = nil; dernierTemps = nil; bonAvant = false
        batterieDepart = UIDevice.current.batteryLevel
        etat = "Initialisation"
        phase = .marche
        UIApplication.shared.isIdleTimerDisabled = true
        let configuration = ARWorldTrackingConfiguration()
        configuration.worldAlignment = .gravity
        arSession.run(configuration, options: [.resetTracking, .removeExistingAnchors])
        // ARKit éteint la lampe s'il démarre juste après : on attend un peu avant de l'allumer.
        let voulue = lampe
        DispatchQueue.main.asyncAfter(deadline: .now() + 1) { if self.phase == .marche && voulue { self.reglerLampe(true) } }
    }

    func arreter() {
        reglerLampe(false)
        arSession.pause()
        UIApplication.shared.isIdleTimerDisabled = false
        suiviBon = false
        phase = .fini
    }

    func reglerLampe(_ allumee: Bool) {
        lampe = allumee
        guard phase == .marche, let appareil = AVCaptureDevice.default(for: .video), appareil.hasTorch else { return }
        do {
            try appareil.lockForConfiguration()
            appareil.torchMode = allumee ? .on : .off
            appareil.unlockForConfiguration()
        } catch {
            message = "La lampe n'a pas répondu."
        }
    }

    // MARK: ARSessionDelegate

    func session(_ session: ARSession, didUpdate frame: ARFrame) {
        guard phase == .marche else { return }
        let dt = dernierTemps.map { min(1, frame.timestamp - $0) } ?? 0
        dernierTemps = frame.timestamp

        var bon = false
        var texte = ""
        switch frame.camera.trackingState {
        case .normal: bon = true; texte = "Suivi bon"
        case .notAvailable: texte = "Suivi indisponible"
        case .limited(let raison):
            switch raison {
            case .initializing: texte = "Initialisation : bouge doucement"
            case .insufficientFeatures: texte = "Trop sombre ou mur trop uni"
            case .excessiveMotion: texte = "Trop rapide"
            case .relocalizing: texte = "Cherche à se repérer"
            @unknown default: texte = "Suivi limité"
            }
        }

        let c = frame.camera.transform.columns.3
        let p = simd_float3(c.x, c.y, c.z)
        if origine == nil, bon { origine = p; dernierPoint = p; trace = [.zero] }
        if let o = origine {
            duree += dt
            if !bon { dureePerdue += dt }
            if let q = precedente, bon, bonAvant, simd_distance(p, q) > 0.5 { sauts += 1 }
            if bon, let d = dernierPoint {
                let pas = Double(simd_length(simd_float2(p.x - d.x, p.z - d.z)))
                if pas >= 0.3 {   // on ignore les petits balancements
                    distance += pas
                    dernierPoint = p
                    trace.append(CGPoint(x: Double(p.x - o.x), y: Double(p.z - o.z)))
                }
            }
            if bon { ecartDepart = Double(simd_length(simd_float2(p.x - o.x, p.z - o.z))) }
        }
        precedente = p
        bonAvant = bon

        if frame.timestamp - dernierAffichage > 0.25 {
            dernierAffichage = frame.timestamp
            suiviBon = bon
            etat = texte
            reperes = frame.rawFeaturePoints?.points.count ?? 0
            lumiere = Double(frame.lightEstimate?.ambientIntensity ?? 0)
            let niveau = UIDevice.current.batteryLevel
            if batterieDepart >= 0, niveau >= 0 { batterie = Int(((batterieDepart - niveau) * 100).rounded()) }
        }
    }

    func session(_ session: ARSession, didFailWithError error: Error) {
        arreter()
        message = "Le suivi s'est arrêté : \(error.localizedDescription)"
    }

    func sessionWasInterrupted(_ session: ARSession) {
        message = "Test interrompu (appel ou changement d'appli) : refais-le."
    }

    var pourcentPerdu: Int { duree > 0 ? Int((dureePerdue / duree * 100).rounded()) : 0 }

    var resume: String {
        """
        Test caméra SOS VDG
        Distance mesurée : \(m(distance)) m
        Écart entre l'arrivée et le départ : \(m(ecartDepart)) m
        Durée : \(Int(duree)) s, suivi perdu \(pourcentPerdu) % du temps
        Corrections brusques : \(sauts)
        Batterie consommée : \(batterie) %
        Dernière lumière : \(Int(lumiere)), détails visibles : \(reperes)
        \(message)
        """
    }
}

func m(_ v: Double) -> String { String(format: "%.1f", v).replacingOccurrences(of: ".", with: ",") }

struct EcranTest: View {
    @StateObject private var suivi = Suivi()

    var body: some View {
        VStack(spacing: 14) {
            Text("SOS VDG : test caméra").font(.title2.bold())
            Text(suivi.phase == .marche ? suivi.etat : suivi.phase == .fini ? "Test terminé" : "Tiens le téléphone devant toi, caméra vers l'avant")
                .font(.headline)
                .foregroundStyle(suivi.phase == .marche ? (suivi.suiviBon ? Color.green : Color.orange) : Color.blue)
                .multilineTextAlignment(.center)
            HStack {
                case1("Parcouru", m(suivi.distance) + " m")
                case1("Du départ", m(suivi.ecartDepart) + " m")
                case1("Perdu", "\(suivi.pourcentPerdu) %")
            }
            HStack {
                case1("Lumière", "\(Int(suivi.lumiere))")
                case1("Détails", "\(suivi.reperes)")
                case1("Batterie", "-\(suivi.batterie) %")
            }
            Trace(points: suivi.trace)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color(white: 0.08), in: RoundedRectangle(cornerRadius: 14))
            if !suivi.message.isEmpty { Text(suivi.message).foregroundStyle(.orange).multilineTextAlignment(.center) }
            Toggle("Lampe du téléphone", isOn: Binding(get: { suivi.lampe }, set: { suivi.reglerLampe($0) }))
                .disabled(suivi.phase == .fini)
            if suivi.phase == .fini { ShareLink("Partager le résultat", item: suivi.resume).frame(minHeight: 44) }
            Button(suivi.phase == .marche ? "Arrêter" : suivi.phase == .fini ? "Nouveau test" : "Démarrer") {
                if suivi.phase == .marche { suivi.arreter() } else { suivi.demarrer() }
            }
            .font(.title3.bold())
            .frame(maxWidth: .infinity, minHeight: 60)
            .background(.blue, in: RoundedRectangle(cornerRadius: 14))
            .foregroundStyle(.white)
        }
        .padding()
        .background(.black)
        .preferredColorScheme(.dark)
    }

    private func case1(_ titre: String, _ valeur: String) -> some View {
        VStack {
            Text(titre).font(.caption).foregroundStyle(.secondary)
            Text(valeur).font(.title2.bold()).monospacedDigit()
        }
        .frame(maxWidth: .infinity)
    }
}

/// Trajet vu de dessus : départ en jaune, position en bleu.
struct Trace: View {
    let points: [CGPoint]

    var body: some View {
        Canvas { ctx, taille in
            guard let premier = points.first, let dernier = points.last else { return }
            let xs = points.map(\.x), ys = points.map(\.y)
            let x0 = xs.min()!, x1 = xs.max()!, y0 = ys.min()!, y1 = ys.max()!
            let k = min((taille.width - 50) / max(5, x1 - x0), (taille.height - 50) / max(5, y1 - y0))
            func e(_ p: CGPoint) -> CGPoint {
                CGPoint(x: taille.width / 2 + (p.x - (x0 + x1) / 2) * k, y: taille.height / 2 + (p.y - (y0 + y1) / 2) * k)
            }
            var chemin = Path()
            chemin.addLines(points.map(e))
            ctx.stroke(chemin, with: .color(.cyan), style: StrokeStyle(lineWidth: 3, lineCap: .round, lineJoin: .round))
            for (p, couleur) in [(premier, Color.yellow), (dernier, Color.blue)] {
                let c = e(p)
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - 7, y: c.y - 7, width: 14, height: 14)), with: .color(couleur))
            }
        }
    }
}
