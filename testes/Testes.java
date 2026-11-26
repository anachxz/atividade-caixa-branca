import java.sql.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.logging.Logger;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class Testes {
    static int total;
    static String hash;
    static class Banco {
        String falha = "", sql = "", parametro = "";
        boolean existe = true, duplicado, fechouC, fechouS, fechouR;
        String nome = "Pessoa Teste", registro;
        int cursor, aberturas;
        Banco() { registro = hash; }
        void falhar(String ponto) throws SQLException { if (falha.equals(ponto)) throw new SQLException("Falha simulada: " + ponto); }
        Connection abrir() throws SQLException {
            aberturas++; falhar("abrir");
            if (falha.equals("nula")) return null;
            return proxy(Connection.class, (p,m,a) -> {
                if(m.getName().equals("close")) { fechouC=true; falhar("close"); return null; }
                if(m.getName().equals("createStatement") || m.getName().equals("prepareStatement")) {
                    falhar("create"); if(a!=null) sql=(String)a[0];
                    return comando(m.getName().equals("prepareStatement"));
                }
                return padrao(m.getReturnType());
            });
        }
        Object comando(boolean preparado) {
            Class<? extends Statement> tipo = preparado ? PreparedStatement.class : Statement.class;
            return proxy(tipo, (p,m,a) -> {
                if(m.getName().equals("close")) { fechouS=true; return null; }
                if(m.getName().equals("setString")) { parametro=(String)a[1]; return null; }
                if(m.getName().equals("executeQuery")) {
                    falhar("execute"); if(a!=null) sql=(String)a[0]; cursor=0;
                    return proxy(ResultSet.class, (q,n,b) -> {
                        if(n.getName().equals("close")) { fechouR=true; return null; }
                        if(n.getName().equals("next")) { falhar("next"); return existe && ++cursor <= (duplicado?2:1); }
                        if(n.getName().equals("getString")) { falhar("get"); return b[0].equals("nome")?nome:registro; }
                        return padrao(n.getReturnType());
                    });
                }
                return padrao(m.getReturnType());
            });
        }
    }
    @SuppressWarnings("unchecked") static <T> T proxy(Class<T> c, InvocationHandler h) {
        return (T)Proxy.newProxyInstance(Testes.class.getClassLoader(),new Class<?>[]{c},h);
    }
    static Object padrao(Class<?> c) { if(c==boolean.class)return false; if(c==int.class)return 0; if(c==long.class)return 0L; return null; }
    static class DriverFalso implements Driver {
        Banco banco;
        public boolean acceptsURL(String url) { return url.startsWith("jdbc:mysql://localhost:3306/loja"); }
        public Connection connect(String url, Properties p) throws SQLException { return acceptsURL(url)?banco.abrir():null; }
        public DriverPropertyInfo[] getPropertyInfo(String u,Properties p){return new DriverPropertyInfo[0];}
        public int getMajorVersion(){return 1;} public int getMinorVersion(){return 0;}
        public boolean jdbcCompliant(){return false;} public Logger getParentLogger(){return Logger.getGlobal();}
    }
    interface Acao { void run() throws Exception; }
    static void verificar(boolean cond) { if(!cond)throw new AssertionError("Resultado inesperado"); }
    static void teste(String id, String descricao, Acao acao) throws Exception {
        acao.run(); total++; System.out.println(id+" | PASSOU | "+descricao);
    }
    static void erro(Acao a) throws Exception { try { a.run(); } catch(SQLException e) { return; } throw new AssertionError("SQLException esperada"); }
    public static void main(String[] args) throws Exception {
        // Credencial e salt exclusivamente sintéticos. Não reutilizar em produção.
        byte[] salt = new byte[16]; Arrays.fill(salt,(byte)7);
        PBEKeySpec spec = new PBEKeySpec("SenhaTeste!".toCharArray(),salt,600000,256);
        hash="pbkdf2-sha256$600000$"+Base64.getEncoder().encodeToString(salt)+"$"+
            Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded()); spec.clearPassword();
        DriverFalso driver=new DriverFalso(); DriverManager.registerDriver(driver);
        try {
            Banco b=new Banco();driver.banco=b;
            teste("L01","C1: conexão retornada",()-> { Connection c=new AutenticacaoLegada().abrirConexao();verificar(c!=null);c.close(); });
            b.falha="abrir";
            teste("L02","C2: erro ocultado e retorno null",()->verificar(new AutenticacaoLegada().abrirConexao()==null));
            Banco sem=new Banco();sem.existe=false;driver.banco=sem;
            teste("L03","A1: sem registro retorna false",()->verificar(!new AutenticacaoLegada().autenticar("teste","errada")));
            Banco sim=new Banco();driver.banco=sim;
            teste("L04","A2: registro retorna true e nome",()-> {var l=new AutenticacaoLegada();verificar(l.autenticar("teste","SenhaTeste!"));verificar(l.getUltimoUsuario().equals("Pessoa Teste"));});
            int i=5;
            for(String ponto:List.of("create","execute","next","get")) {
                Banco f=new Banco();f.falha=ponto;driver.banco=f;
                teste("L0"+i++,"Exceção em "+ponto+": false silencioso",()->verificar(!new AutenticacaoLegada().autenticar("teste","SenhaTeste!")));
            }
            Banco f=new Banco();f.falha="abrir";driver.banco=f;
            teste("L09","Conexão falha; NPE capturada; false",()->verificar(!new AutenticacaoLegada().autenticar("teste","x")));
            Banco estado=new Banco();driver.banco=estado;
            teste("L10","DEFEITO: sucesso seguido de inexistente mantém true/nome",()-> {var l=new AutenticacaoLegada();l.autenticar("teste","SenhaTeste!");estado.existe=false;verificar(l.autenticar("outro","errada"));verificar(!l.getUltimoUsuario().isEmpty());});
            Banco inj=new Banco();driver.banco=inj;
            teste("L11","DEFEITO: entrada altera texto SQL (sem executar MySQL)",()-> {new AutenticacaoLegada().autenticar("' OR '1'='1' -- ","x");verificar(inj.sql.contains("OR '1'='1'"));});
            teste("L12","DEFEITO: recursos JDBC não fechados",()->verificar(!inj.fechouC&&!inj.fechouS&&!inj.fechouR));
            Banco n=new Banco();n.existe=false;driver.banco=n;
            teste("L13","DEFEITO: null vira literal SQL 'null'",()-> {new AutenticacaoLegada().autenticar(null,null);verificar(n.sql.contains("'null'"));});
            Banco r=new Banco();var revisado=new AutenticacaoRevisada(r::abrir);
            teste("R01","Login válido, hash verificado, todos recursos fechados",()-> {verificar(revisado.autenticar("teste","SenhaTeste!"));verificar(r.fechouC&&r.fechouS&&r.fechouR);});
            teste("R02","Senha incorreta após sucesso: false e nome limpo",()-> {verificar(!revisado.autenticar("teste","errada"));verificar(revisado.getUltimoUsuario().isEmpty());});
            r.existe=false;
            teste("R03","Usuário inexistente: false",()->verificar(!revisado.autenticar("ausente","x")));
            teste("R04","Nulos, vazios e limites excedidos: false, sem acesso ao banco",()-> {
                int antes=r.aberturas;
                for(String[] par:new String[][]{{null,"x"},{"","x"},{"  ","x"},{"x",null},{"x",""},{"u".repeat(101),"x"},{"x","p".repeat(1025)}})verificar(!revisado.autenticar(par[0],par[1]));
                verificar(antes==r.aberturas);
            });
            teste("R05","Injeção permanece parâmetro, SQL fixo",()-> {verificar(!revisado.autenticar("' OR '1'='1' -- ","x"));verificar(r.sql.endsWith("usuario = ?"));verificar(r.parametro.equals("' OR '1'='1' -- "));});
            teste("R06","Limites 100/1024 aceitos pela validação",()-> {int antes=r.aberturas;verificar(!revisado.autenticar("u".repeat(100),"p".repeat(1024)));verificar(r.aberturas==antes+1);});
            int j=7;
            for(String ponto:List.of("abrir","nula","create","execute","next","get","close")) {
                Banco e=new Banco();e.falha=ponto;var a=new AutenticacaoRevisada(e::abrir);
                teste(String.format("R%02d",j++),"Erro "+ponto+" propagado; estado limpo",()-> {erro(()->a.autenticar("teste","SenhaTeste!"));verificar(a.getUltimoUsuario().isEmpty()); if(!List.of("abrir","nula").contains(ponto))verificar(e.fechouC);});
            }
            Banco ruim=new Banco();ruim.registro="invalido";
            teste("R14","Hash malformado: SQLException e fechamento",()-> {erro(()->new AutenticacaoRevisada(ruim::abrir).autenticar("teste","SenhaTeste!"));verificar(ruim.fechouC&&ruim.fechouS&&ruim.fechouR);});
            Banco dup=new Banco();dup.duplicado=true;
            teste("R15","Duplicidade: SQLException",()->erro(()->new AutenticacaoRevisada(dup::abrir).autenticar("teste","SenhaTeste!")));
            Banco nome=new Banco();nome.nome=null;
            teste("R16","Nome ausente: SQLException",()->erro(()->new AutenticacaoRevisada(nome::abrir).autenticar("teste","SenhaTeste!")));
        } finally {DriverManager.deregisterDriver(driver);}
        System.out.println("TOTAL: "+total+" verificações passaram. L10-L13 confirmam defeitos, não aprovação funcional do legado.");
    }
}
