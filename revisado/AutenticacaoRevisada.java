import java.sql.*;
import java.util.Objects;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.util.Base64;

/** Uma instância por fluxo de login. Não compartilhar entre sessões/threads. */
public final class AutenticacaoRevisada {
    @FunctionalInterface public interface Conexoes { Connection abrir() throws SQLException; }
    private final Conexoes conexoes;
    private String ultimoUsuario = "";
    public AutenticacaoRevisada(Conexoes conexoes) { this.conexoes = Objects.requireNonNull(conexoes); }

    /** Configuração externa; nunca usar root em uma aplicação real. */
    public static AutenticacaoRevisada doAmbiente() {
        String url = obrigatoria("DB_URL");
        String user = obrigatoria("DB_USER");
        String password = obrigatoria("DB_PASSWORD");
        return new AutenticacaoRevisada(() -> DriverManager.getConnection(url, user, password));
    }
    private static String obrigatoria(String chave) {
        String valor = System.getenv(chave);
        if (valor == null || valor.isBlank()) throw new IllegalStateException("Configuração ausente: " + chave);
        return valor;
    }
    public Connection abrirConexao() throws SQLException {
        Connection c = conexoes.abrir();
        if (c == null) throw new SQLException("Fornecedor retornou conexão nula");
        return c;
    }
    /** Senhas não são normalizadas. Erro de infraestrutura é propagado, não vira login inválido. */
    public boolean autenticar(String usuario, String senha) throws SQLException {
        ultimoUsuario = "";
        if (usuario == null || usuario.isBlank() || usuario.length() > 100
                || senha == null || senha.isEmpty() || senha.length() > 1024) return false;
        String nome;
        try (Connection c = abrirConexao();
             PreparedStatement ps = c.prepareStatement("SELECT nome, senha_hash FROM usuarios WHERE usuario = ?")) {
            ps.setString(1, usuario);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return false;
                nome = rs.getString("nome");
                if (!verificarSenha(senha, rs.getString("senha_hash"))) return false;
                if (nome == null || nome.isBlank()) throw new SQLException("Cadastro sem nome");
                if (rs.next()) throw new SQLException("Usuário duplicado");
            }
        }
        // Publicar o estado somente depois de todos os recursos serem fechados com sucesso.
        ultimoUsuario = nome;
        return true;
    }
    /** Formato: pbkdf2-sha256$iterações$salt-base64$hash-base64. */
    static boolean verificarSenha(String senha, String registro) throws SQLException {
        PBEKeySpec spec = null;
        try {
            String[] partes = registro.split("\\$", -1);
            if (partes.length != 4 || !partes[0].equals("pbkdf2-sha256")) throw new IllegalArgumentException();
            int iteracoes = Integer.parseInt(partes[1]);
            byte[] salt = Base64.getDecoder().decode(partes[2]);
            byte[] hash = Base64.getDecoder().decode(partes[3]);
            if (iteracoes < 600000 || iteracoes > 2000000 || salt.length < 16 || hash.length != 32)
                throw new IllegalArgumentException();
            spec = new PBEKeySpec(senha.toCharArray(), salt, iteracoes, 256);
            byte[] calculado = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return MessageDigest.isEqual(hash, calculado);
        } catch (java.security.GeneralSecurityException | RuntimeException e) {
            throw new SQLException("Registro de senha inválido ou algoritmo indisponível", e);
        } finally {
            if (spec != null) spec.clearPassword();
        }
    }
    public String getUltimoUsuario() { return ultimoUsuario; }
}
