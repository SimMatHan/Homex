// Renders the TV launcher banner (320x180 dp at xhdpi = 640x360 px) for Homex.
// Usage: swift tools/make_banner.swift app/src/main/res/drawable-xhdpi/banner.png
import AppKit

let width = 640, height = 360
let output = CommandLine.arguments.count > 1 ? CommandLine.arguments[1] : "banner.png"
guard let rep = NSBitmapImageRep(
    bitmapDataPlanes: nil, pixelsWide: width, pixelsHigh: height, bitsPerSample: 8, samplesPerPixel: 4,
    hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0
) else { fatalError("bitmap") }
NSGraphicsContext.saveGraphicsState()
NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)

let violet = NSColor(red: 0x8B/255, green: 0x5C/255, blue: 0xF6/255, alpha: 1)
let pink = NSColor(red: 0xEC/255, green: 0x48/255, blue: 0x99/255, alpha: 1)
let canvas = NSColor(red: 0x09/255, green: 0x09/255, blue: 0x0D/255, alpha: 1)
canvas.setFill(); NSRect(x: 0, y: 0, width: width, height: height).fill()
// Soft brand glow in the corner.
NSGradient(colors: [violet.withAlphaComponent(0.55), canvas.withAlphaComponent(0)])!
    .draw(fromCenter: NSPoint(x: 560, y: 320), radius: 0, toCenter: NSPoint(x: 560, y: 320), radius: 360, options: [])

// Mark: H with a play triangle as crossbar, in the gradient.
let mark = NSBezierPath()
mark.appendRoundedRect(NSRect(x: 70, y: 110, width: 30, height: 140), xRadius: 8, yRadius: 8)
mark.appendRoundedRect(NSRect(x: 160, y: 110, width: 30, height: 140), xRadius: 8, yRadius: 8)
mark.move(to: NSPoint(x: 110, y: 210)); mark.line(to: NSPoint(x: 152, y: 180)); mark.line(to: NSPoint(x: 110, y: 150)); mark.close()
NSGraphicsContext.saveGraphicsState()
mark.addClip()
NSGradient(starting: violet, ending: pink)!.draw(in: NSRect(x: 70, y: 110, width: 120, height: 140), angle: -45)
NSGraphicsContext.restoreGraphicsState()

let title = NSAttributedString(string: "Homex", attributes: [
    .font: NSFont.systemFont(ofSize: 96, weight: .heavy), .foregroundColor: NSColor.white, .kern: -2,
])
title.draw(at: NSPoint(x: 220, y: 118))
NSGraphicsContext.restoreGraphicsState()
try rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: output))
print("Wrote \(output)")
