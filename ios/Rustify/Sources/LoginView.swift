import SwiftUI
import UIKit

struct LoginView: View {
    @ObservedObject var store: RustifyStore
    @Environment(\.openURL) private var openURL
    @State private var copied = false

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [Color(red: 16/255, green: 36/255, blue: 24/255), RustifyTheme.background],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            VStack(spacing: 24) {
                Spacer()

                ZStack {
                    RoundedRectangle(cornerRadius: 28, style: .continuous)
                        .fill(RustifyTheme.surfaceElevated)
                        .frame(width: 96, height: 96)
                    Image(systemName: "waveform.circle.fill")
                        .font(.system(size: 56))
                        .foregroundColor(RustifyTheme.accent)
                }

                VStack(spacing: 8) {
                    Text("Rustify")
                        .font(.largeTitle.bold())
                        .foregroundColor(.white)
                    Text("Cliente nativo SwiftUI con el motor Rust de velkchor/rustify")
                        .font(.subheadline)
                        .foregroundColor(RustifyTheme.textSecondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 28)
                }

                if let info = store.deviceLogin {
                    VStack(spacing: 16) {
                        Text("Ingresa este código en Spotify")
                            .font(.subheadline)
                            .foregroundColor(RustifyTheme.textSecondary)

                        Text(info.userCode)
                            .font(.system(size: 32, weight: .bold, design: .monospaced))
                            .foregroundColor(.white)
                            .padding(.vertical, 12)
                            .padding(.horizontal, 24)
                            .background(RustifyTheme.surfaceElevated)
                            .cornerRadius(14)
                            .onTapGesture {
                                UIPasteboard.general.string = info.userCode
                                copied = true
                            }

                        if copied {
                            Text("Código copiado")
                                .font(.caption)
                                .foregroundColor(RustifyTheme.accent)
                        }

                        Button {
                            let target = info.verificationUriComplete.isEmpty ? info.verificationUri : info.verificationUriComplete
                            if let url = URL(string: target) {
                                openURL(url)
                            }
                        } label: {
                            Label("Abrir Spotify para autorizar", systemImage: "safari.fill")
                                .font(.headline)
                                .foregroundColor(.black)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 14)
                                .background(RustifyTheme.accent)
                                .cornerRadius(28)
                        }

                        HStack(spacing: 8) {
                            ProgressView().tint(RustifyTheme.accent)
                            Text(store.loginStatusText ?? "Esperando autorización...")
                                .font(.footnote)
                                .foregroundColor(RustifyTheme.textSecondary)
                        }

                        Button("Cancelar") {
                            store.cancelDeviceLogin()
                        }
                        .font(.subheadline)
                        .foregroundColor(RustifyTheme.textSecondary)
                    }
                    .padding(20)
                    .background(RustifyTheme.surface)
                    .cornerRadius(20)
                    .padding(.horizontal, 20)
                } else {
                    VStack(spacing: 14) {
                        Button {
                            Task { await store.startDeviceLogin() }
                        } label: {
                            if store.isRequestingCode {
                                ProgressView()
                                    .tint(.black)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                            } else {
                                Text("Conectar con Spotify")
                                    .font(.headline)
                                    .foregroundColor(.black)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                            }
                        }
                        .background(RustifyTheme.accent)
                        .cornerRadius(28)
                        .disabled(store.isRequestingCode)

                        if let status = store.loginStatusText {
                            Text(status)
                                .font(.footnote)
                                .foregroundColor(RustifyTheme.textSecondary)
                        }
                    }
                    .padding(.horizontal, 28)
                }

                Spacer()

                Text("Requiere cuenta de Spotify (audio de alta calidad en Premium).")
                    .font(.caption2)
                    .foregroundColor(RustifyTheme.textSecondary.opacity(0.8))
                    .multilineTextAlignment(.center)
                    .padding(.bottom, 16)
            }
        }
    }
}
