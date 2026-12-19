// Renders the TV launcher banner (320x180 dp at xhdpi = 640x360 px).
// Usage: swift tools/make_banner.swift app/src/main/res/drawable-xhdpi/banner.png
import AppKit

let width = 640, height = 360
let output = CommandLine.arguments.count > 1 ? CommandLine.arguments[1] : "banner.png"

guard let rep = NSBitmapImageRep(
    bitmapDataPlanes: nil, pixelsWide: width, pixelsHigh: height,
    bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false,
    colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0
) else { fatalError("Could not create bitmap") }

NSGraphicsContext.saveGraphicsState()
NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)

// Dark background with a subtle vertical gradient.
let gradient = NSGradient(
    starting: NSColor(red: 0.10, green: 0.11, blue: 0.14, alpha: 1),
    ending: NSColor(red: 0.04, green: 0.05, blue: 0.06, alpha: 1)
)!
gradient.draw(in: NSRect(x: 0, y: 0, width: width, height: height), angle: -90)

// Accent bar.
let accent = NSColor(red: 0.898, green: 0.627, blue: 0.051, alpha: 1)
accent.setFill()
NSBezierPath(roundedRect: NSRect(x: 64, y: 118, width: 10, height: 124), xRadius: 5, yRadius: 5).fill()

// Title.
let title = NSAttributedString(string: "Plex Home", attributes: [
    .font: NSFont.systemFont(ofSize: 92, weight: .bold),
    .foregroundColor: NSColor.white,
])
title.draw(at: NSPoint(x: 96, y: 128))

NSGraphicsContext.restoreGraphicsState()

guard let png = rep.representation(using: .png, properties: [:]) else { fatalError("PNG encoding failed") }
try png.write(to: URL(fileURLWithPath: output))
print("Wrote \(output)")
