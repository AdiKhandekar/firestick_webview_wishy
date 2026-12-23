import com.google.zxing.*;
import com.google.zxing.qrcode.QRCodeWriter;
import com.adikhandekar.streamy.remote.CodeReaderKt;
import java.util.Objects;

public class ScannerSmoke {
    public static void main(String[] args) throws Exception {
        String ticket="streamy5|192.168.1.2|"+"a".repeat(43)+"|"+"b".repeat(43);
        for(String value: new String[]{ticket,"https://example.org"}) {
            var m = new QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,440,440);
            int[] pixels=new int[440*440];
            byte[] bytes=new byte[464*440];
            for(int y=0;y<440;y++) for(int x=0;x<440;x++) {
                pixels[y*440+x]=m.get(x,y)?0xff000000:-1;
                bytes[y*464+x]=(byte)(m.get(y,439-x)?0:-1);
            }
            String expected=value.equals(ticket)?ticket:null;
            if(!Objects.equals(expected,CodeReaderKt.decodeCode(new RGBLuminanceSource(440,440,pixels))))
                throw new AssertionError("Photo scan");
            if(!Objects.equals(expected,CodeReaderKt.decodeCode(new PlanarYUVLuminanceSource(bytes,464,440,0,0,440,440,false))))
                throw new AssertionError("Camera scan");
        }
    }
}
